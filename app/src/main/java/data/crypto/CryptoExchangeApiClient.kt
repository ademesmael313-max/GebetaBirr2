package com.gebetabirr.ethiopia.data.crypto

import android.util.Base64
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads account balances and, for Binance, read-only history endpoints directly from exchanges.
 * This client does not create orders, initiate transfers, or submit withdrawals.
 */
@Singleton
class CryptoExchangeApiClient @Inject constructor() {

    suspend fun fetchBalances(
        exchange: CryptoExchange,
        credentials: CryptoApiCredentials
    ): List<CryptoBalance> = withContext(Dispatchers.IO) {
        try {
            val fetched = when (exchange) {
                CryptoExchange.BINANCE -> fetchBinance(credentials)
                CryptoExchange.COINBASE -> fetchCoinbase(credentials)
                CryptoExchange.KRAKEN -> fetchKraken(credentials)
                CryptoExchange.BYBIT -> fetchBybit(credentials)
                CryptoExchange.OKX -> fetchOkx(credentials)
            }
            fetched.groupBy(CryptoBalance::asset).map { (_, sameAsset) ->
                val first = sameAsset.first()
                first.copy(
                    amount = sameAsset
                        .map { it.amount.toBigDecimal() }
                        .fold(BigDecimal.ZERO) { total, value -> total.add(value) }
                        .stripTrailingZeros()
                        .toPlainString(),
                    asOfEpochMs = sameAsset.maxOf { it.asOfEpochMs }
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: CryptoApiException) {
            throw error
        } catch (_: Exception) {
            throw CryptoApiException(
                "Could not read ${exchange.displayName} balances. Check the API key, permissions, and internet connection."
            )
        }
    }

    /**
     * Fetches Binance deposit, withdrawal, fiat, and Pay history with signed GET requests.
     * Other exchanges do not have transaction-history adapters in this app yet.
     */
    suspend fun fetchTransactions(
        exchange: CryptoExchange,
        credentials: CryptoApiCredentials
    ): CryptoActivityFetchResult = withContext(Dispatchers.IO) {
        if (exchange != CryptoExchange.BINANCE) {
            throw CryptoApiException("Transaction history is currently available for Binance only.")
        }

        val transactions = mutableListOf<CryptoTransaction>()
        val failedSources = mutableListOf<String>()
        val truncatedSources = mutableListOf<String>()
        var successfulSources = 0

        fun fetchSource(source: String, action: () -> SourceFetchResult) {
            try {
                val result = action()
                transactions += result.transactions
                truncatedSources += if (result.truncated) listOf(source) else emptyList()
                successfulSources++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failedSources += source
            }
        }

        fetchSource("deposits") { fetchBinanceDeposits(credentials) }
        fetchSource("withdrawals") { fetchBinanceWithdrawals(credentials) }
        fetchSource("fiatDeposits") { fetchBinanceFiatOrders(credentials, transactionType = 0) }
        fetchSource("fiatWithdrawals") { fetchBinanceFiatOrders(credentials, transactionType = 1) }
        fetchSource("fiatBuys") { fetchBinanceFiatPayments(credentials, transactionType = 0) }
        fetchSource("fiatSells") { fetchBinanceFiatPayments(credentials, transactionType = 1) }
        fetchSource("pay") { fetchBinancePayHistory(credentials) }

        CryptoActivityFetchResult(
            transactions = transactions.distinctBy(CryptoTransaction::id),
            failedSources = failedSources,
            truncatedSources = truncatedSources,
            successfulSources = successfulSources,
            attemptedSources = BINANCE_HISTORY_SOURCE_COUNT
        )
    }

    private fun fetchBinance(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val response = binanceJsonObject(
            "/api/v3/account",
            linkedMapOf("recvWindow" to "5000"),
            credentials
        )
        val timestamp = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val balances = response.optJSONArray("balances") ?: JSONArray()
        for (index in 0 until balances.length()) {
            val item = balances.optJSONObject(index) ?: continue
            val free = item.text("free").toBigDecimalOrNull() ?: BigDecimal.ZERO
            val locked = item.text("locked").toBigDecimalOrNull() ?: BigDecimal.ZERO
            addBalance(CryptoExchange.BINANCE, item.text("asset"), free + locked, timestamp, rows)
        }
        return rows
    }

    private fun fetchBinanceDeposits(credentials: CryptoApiCredentials): SourceFetchResult {
        val (startTime, endTime) = recentBinanceWalletWindow()
        val rows = mutableListOf<CryptoTransaction>()
        var offset = 0
        var truncated = false
        repeat(MAX_OFFSET_PAGES) { pageIndex ->
            val response = binanceJsonArray(
                "/sapi/v1/capital/deposit/hisrec",
                linkedMapOf(
                    "startTime" to startTime.toString(),
                    "endTime" to endTime.toString(),
                    "offset" to offset.toString(),
                    "limit" to BINANCE_WALLET_PAGE_SIZE.toString()
                ),
                credentials
            )
            response.forEachObject { item ->
                val amount = item.text("amount").toDecimalAmount() ?: return@forEachObject
                val asset = item.text("coin").trim().uppercase()
                val timestamp = item.epochMillis("insertTime", "completeTime")
                if (asset.isBlank() || timestamp <= 0L) return@forEachObject
                val providerId = item.text("id").ifBlank { item.text("txId") }
                rows += CryptoTransaction(
                    id = stableHistoryId("deposit", providerId, timestamp, asset, amount.first),
                    exchangeCode = CryptoExchange.BINANCE.code,
                    kind = "deposit",
                    asset = asset,
                    amount = amount.first,
                    isIncoming = true,
                    timestampEpochMs = timestamp,
                    status = depositStatus(item.text("status")),
                    details = item.text("network").takeIf(String::isNotBlank)
                )
            }
            offset += response.length()
            if (response.length() < BINANCE_WALLET_PAGE_SIZE) return SourceFetchResult(rows)
            if (pageIndex == MAX_OFFSET_PAGES - 1) truncated = true
        }
        return SourceFetchResult(rows, truncated)
    }

    private fun fetchBinanceWithdrawals(credentials: CryptoApiCredentials): SourceFetchResult {
        val (startTime, endTime) = recentBinanceWalletWindow()
        val rows = mutableListOf<CryptoTransaction>()
        var offset = 0
        var truncated = false
        repeat(MAX_OFFSET_PAGES) { pageIndex ->
            val response = binanceJsonArray(
                "/sapi/v1/capital/withdraw/history",
                linkedMapOf(
                    "startTime" to startTime.toString(),
                    "endTime" to endTime.toString(),
                    "offset" to offset.toString(),
                    "limit" to BINANCE_WALLET_PAGE_SIZE.toString()
                ),
                credentials
            )
            response.forEachObject { item ->
                val amount = item.text("amount").toDecimalAmount() ?: return@forEachObject
                val asset = item.text("coin").trim().uppercase()
                val timestamp = item.epochMillis("applyTime", "completeTime")
                if (asset.isBlank() || timestamp <= 0L) return@forEachObject
                val providerId = item.text("id").ifBlank { item.text("withdrawOrderId") }
                val fee = item.text("transactionFee").toDecimalAmount()?.first
                rows += CryptoTransaction(
                    id = stableHistoryId("withdrawal", providerId, timestamp, asset, amount.first),
                    exchangeCode = CryptoExchange.BINANCE.code,
                    kind = "withdrawal",
                    asset = asset,
                    amount = amount.first,
                    isIncoming = false,
                    timestampEpochMs = timestamp,
                    status = withdrawalStatus(item.text("status")),
                    feeAmount = fee,
                    feeAsset = asset.takeIf { fee != null },
                    details = item.text("network").takeIf(String::isNotBlank)
                )
            }
            offset += response.length()
            if (response.length() < BINANCE_WALLET_PAGE_SIZE) return SourceFetchResult(rows)
            if (pageIndex == MAX_OFFSET_PAGES - 1) truncated = true
        }
        return SourceFetchResult(rows, truncated)
    }

    private fun fetchBinanceFiatOrders(
        credentials: CryptoApiCredentials,
        transactionType: Int
    ): SourceFetchResult {
        val now = System.currentTimeMillis()
        val response = binanceEnvelopeArray(
            "/sapi/v1/fiat/orders",
            linkedMapOf(
                "transactionType" to transactionType.toString(),
                "beginTime" to (now - BINANCE_FIAT_WINDOW_MS).toString(),
                "endTime" to now.toString(),
                "page" to "1",
                "rows" to BINANCE_FIAT_PAGE_SIZE.toString()
            ),
            credentials
        )
        val kind = if (transactionType == 0) "fiat_deposit" else "fiat_withdrawal"
        val rows = mutableListOf<CryptoTransaction>()
        response.data.forEachObject { item ->
            val amount = (item.text("amount").ifBlank { item.text("indicatedAmount") })
                .toDecimalAmount() ?: return@forEachObject
            val asset = item.text("fiatCurrency").trim().uppercase()
            val timestamp = item.epochMillis("createTime", "updateTime")
            if (asset.isBlank() || timestamp <= 0L) return@forEachObject
            val providerId = item.text("orderNo")
            val fee = item.text("totalFee").toDecimalAmount()?.first
            rows += CryptoTransaction(
                id = stableHistoryId(kind, providerId, timestamp, asset, amount.first),
                exchangeCode = CryptoExchange.BINANCE.code,
                kind = kind,
                asset = asset,
                amount = amount.first,
                isIncoming = transactionType == 0,
                timestampEpochMs = timestamp,
                status = item.text("status").ifBlank { "Unknown" },
                feeAmount = fee,
                feeAsset = asset.takeIf { fee != null },
                details = item.text("method").takeIf(String::isNotBlank)
            )
        }
        return SourceFetchResult(
            rows,
            truncated = response.total > response.data.length() ||
                (response.total == 0 && response.data.length() == BINANCE_FIAT_PAGE_SIZE)
        )
    }

    private fun fetchBinanceFiatPayments(
        credentials: CryptoApiCredentials,
        transactionType: Int
    ): SourceFetchResult {
        val now = System.currentTimeMillis()
        val rows = mutableListOf<CryptoTransaction>()
        var truncated = false
        var page = 1
        repeat(MAX_FIAT_PAYMENT_PAGES) { pageIndex ->
            val response = binanceEnvelopeArray(
                "/sapi/v1/fiat/payments",
                linkedMapOf(
                    "transactionType" to transactionType.toString(),
                    "beginTime" to (now - BINANCE_FIAT_WINDOW_MS).toString(),
                    "endTime" to now.toString(),
                    "page" to page.toString(),
                    "rows" to BINANCE_FIAT_PAGE_SIZE.toString()
                ),
                credentials
            )
            val kind = if (transactionType == 0) "fiat_buy" else "fiat_sell"
            response.data.forEachObject { item ->
                val cryptoAmountText = if (transactionType == 0) {
                    item.text("obtainAmount")
                } else {
                    item.text("sourceAmount")
                }
                val fiatAmountText = if (transactionType == 0) {
                    item.text("sourceAmount")
                } else {
                    item.text("obtainAmount")
                }
                val amount = cryptoAmountText.toDecimalAmount() ?: return@forEachObject
                val asset = item.text("cryptoCurrency").trim().uppercase()
                val quoteAmount = fiatAmountText.toDecimalAmount()?.first
                val quoteAsset = item.text("fiatCurrency").trim().uppercase()
                val timestamp = item.epochMillis("createTime", "updateTime")
                if (asset.isBlank() || timestamp <= 0L) return@forEachObject
                val providerId = item.text("orderNo")
                val fee = item.text("totalFee").toDecimalAmount()?.first
                rows += CryptoTransaction(
                    id = stableHistoryId(kind, providerId, timestamp, asset, amount.first),
                    exchangeCode = CryptoExchange.BINANCE.code,
                    kind = kind,
                    asset = asset,
                    amount = amount.first,
                    isIncoming = transactionType == 0,
                    timestampEpochMs = timestamp,
                    status = item.text("status").ifBlank { "Unknown" },
                    secondaryAmount = quoteAmount,
                    secondaryAsset = quoteAsset.takeIf(String::isNotBlank),
                    secondaryIsIncoming = transactionType == 1,
                    feeAmount = fee,
                    feeAsset = quoteAsset.takeIf { fee != null && it.isNotBlank() },
                    details = item.text("paymentMethod").takeIf(String::isNotBlank)
                )
            }
            if (response.data.length() < BINANCE_FIAT_PAGE_SIZE) {
                return SourceFetchResult(rows, truncated = response.total > 0 && rows.size < response.total)
            }
            page++
            if (pageIndex == MAX_FIAT_PAYMENT_PAGES - 1) {
                truncated = if (response.total > 0) {
                    rows.size < response.total
                } else {
                    response.data.length() == BINANCE_FIAT_PAGE_SIZE
                }
            } else if (response.total > 0 && rows.size >= response.total) {
                return SourceFetchResult(rows)
            }
        }
        return SourceFetchResult(rows, truncated)
    }

    private fun fetchBinancePayHistory(credentials: CryptoApiCredentials): SourceFetchResult {
        val now = System.currentTimeMillis()
        val rows = mutableListOf<CryptoTransaction>()
        var truncated = false
        for ((startTime, endTime) in binancePayHistoryWindows(now)) {
            val response = binanceEnvelopeArray(
                "/sapi/v1/pay/transactions",
                linkedMapOf(
                    "startTime" to startTime.toString(),
                    "endTime" to endTime.toString(),
                    "limit" to BINANCE_PAY_PAGE_SIZE.toString()
                ),
                credentials
            )
            response.data.forEachObject { item ->
                val rawAmount = item.text("amount").toBigDecimalOrNull()
                    ?: return@forEachObject
                if (rawAmount.signum() == 0) return@forEachObject
                val amount = rawAmount.abs().stripTrailingZeros().toPlainString()
                val asset = item.text("currency").trim().uppercase()
                val timestamp = item.epochMillis("transactionTime")
                if (asset.isBlank() || timestamp <= 0L) return@forEachObject
                val isIncoming = rawAmount.signum() > 0
                val info = item.optJSONObject(if (isIncoming) "payerInfo" else "receiverInfo")
                val counterparty = info?.text("name")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) != "null" }
                val orderType = item.text("orderType").trim()
                val providerId = item.text("transactionId")
                rows += CryptoTransaction(
                    id = stableHistoryId("pay", providerId, timestamp, asset, amount),
                    exchangeCode = CryptoExchange.BINANCE.code,
                    kind = "pay",
                    asset = asset,
                    amount = amount,
                    isIncoming = isIncoming,
                    timestampEpochMs = timestamp,
                    status = item.text("status").ifBlank { "Completed" },
                    details = orderType.takeIf(String::isNotBlank),
                    counterparty = counterparty
                )
            }
            if (response.data.length() >= BINANCE_PAY_PAGE_SIZE) truncated = true
        }
        return SourceFetchResult(rows, truncated)
    }

    private fun binancePayHistoryWindows(now: Long): List<Pair<Long, Long>> {
        val oldestCalendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
            .apply {
                timeInMillis = now
                add(java.util.Calendar.MONTH, -BINANCE_PAY_HISTORY_MONTHS)
            }
        val oldest = oldestCalendar.timeInMillis
        val windows = mutableListOf<Pair<Long, Long>>()
        var start = oldest
        while (start < now) {
            val end = minOf(start + BINANCE_MAX_TIME_WINDOW_MS, now)
            windows += start to end
            start = end + 1
        }
        return windows
    }

    private fun recentBinanceWalletWindow(): Pair<Long, Long> {
        val end = System.currentTimeMillis()
        return (end - BINANCE_MAX_TIME_WINDOW_MS) to end
    }

    private fun stableHistoryId(
        kind: String,
        providerId: String,
        timestamp: Long,
        asset: String,
        amount: String
    ): String {
        val sourceId = providerId.trim().takeIf(String::isNotBlank)
            ?: "$timestamp-$asset-$amount"
        return "$kind:$sourceId"
    }

    private fun JSONObject.text(key: String): String {
        val value = opt(key) ?: return ""
        if (value == JSONObject.NULL) return ""
        return value.toString().trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
    }

    private fun JSONObject.epochMillis(vararg keys: String): Long {
        for (key in keys) {
            val value = opt(key) ?: continue
            val timestamp = when (value) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull() ?: parseBinanceUtcTime(value)
                else -> 0L
            }
            if (timestamp > 0) return timestamp
        }
        return 0L
    }

    private fun parseBinanceUtcTime(value: String): Long = try {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(value)?.time ?: 0L
    } catch (_: Exception) {
        0L
    }

    private fun String.toDecimalAmount(): Pair<String, Boolean>? {
        val value = toBigDecimalOrNull() ?: return null
        if (value.signum() == 0) return null
        return value.abs().stripTrailingZeros().toPlainString() to (value.signum() > 0)
    }

    private fun depositStatus(status: String): String = when (status.toIntOrNull()) {
        0 -> "Pending"
        1 -> "Completed"
        2 -> "Rejected"
        6 -> "Credited; locked"
        7 -> "Invalid deposit"
        8 -> "Awaiting confirmation"
        else -> status.ifBlank { "Unknown" }
    }

    private fun withdrawalStatus(status: String): String = when (status.toIntOrNull()) {
        0 -> "Email sent"
        2 -> "Awaiting approval"
        3 -> "Rejected"
        4 -> "Processing"
        6 -> "Completed"
        else -> status.ifBlank { "Unknown" }
    }

    private fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (index in 0 until length()) optJSONObject(index)?.let(block)
    }

    private fun fetchKraken(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val path = "/0/private/Balance"
        val nonce = "${System.currentTimeMillis()}000"
        val postData = "nonce=$nonce"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((nonce + postData).toByteArray(UTF_8))
        val signatureInput = path.toByteArray(UTF_8) + digest
        val secret = Base64.decode(credentials.apiSecret, Base64.DEFAULT)
        val signature = Base64.encodeToString(
            hmac("HmacSHA512", secret, signatureInput),
            Base64.NO_WRAP
        )
        val response = requestJson(
            url = "https://api.kraken.com$path",
            method = "POST",
            headers = mapOf(
                "API-Key" to credentials.apiKey,
                "API-Sign" to signature,
                "Content-Type" to "application/x-www-form-urlencoded"
            ),
            body = postData
        )
        val errors = response.optJSONArray("error") ?: JSONArray()
        if (errors.length() > 0) {
            throw CryptoApiException("Kraken rejected the request. Check the key's Query Funds permission and nonce settings.")
        }
        val result = response.optJSONObject("result") ?: JSONObject()
        val timestamp = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val keys = result.keys()
        while (keys.hasNext()) {
            val rawAsset = keys.next()
            val amount = result.optString(rawAsset).toBigDecimalOrNull() ?: continue
            addBalance(CryptoExchange.KRAKEN, normalizeKrakenAsset(rawAsset), amount, timestamp, rows)
        }
        return rows
    }

    private fun fetchBybit(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val timestamp = System.currentTimeMillis().toString()
        val receiveWindow = "5000"
        val query = "accountType=UNIFIED"
        val signPayload = "$timestamp${credentials.apiKey}$receiveWindow$query"
        val signature = hmacHex(
            "HmacSHA256",
            credentials.apiSecret.toByteArray(UTF_8),
            signPayload.toByteArray(UTF_8)
        )
        val response = requestJson(
            url = "https://api.bybit.com/v5/account/wallet-balance?$query",
            headers = mapOf(
                "X-BAPI-API-KEY" to credentials.apiKey,
                "X-BAPI-SIGN" to signature,
                "X-BAPI-TIMESTAMP" to timestamp,
                "X-BAPI-RECV-WINDOW" to receiveWindow
            )
        )
        if (response.optInt("retCode", -1) != 0) {
            throw CryptoApiException("Bybit rejected the request. Check the key's read-only wallet permission and account type.")
        }
        val timestampNow = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val accounts = response.optJSONObject("result")?.optJSONArray("list") ?: JSONArray()
        for (accountIndex in 0 until accounts.length()) {
            val account = accounts.optJSONObject(accountIndex) ?: continue
            val coins = account.optJSONArray("coin") ?: continue
            for (coinIndex in 0 until coins.length()) {
                val coin = coins.optJSONObject(coinIndex) ?: continue
                addBalance(
                    CryptoExchange.BYBIT,
                    coin.optString("coin"),
                    coin.optString("walletBalance").toBigDecimalOrNull() ?: BigDecimal.ZERO,
                    timestampNow,
                    rows
                )
            }
        }
        return rows
    }

    private fun fetchOkx(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val path = "/api/v5/account/balance"
        val timestampText = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        val signPayload = "$timestampText" + "GET" + path
        val signature = Base64.encodeToString(
            hmac(
                "HmacSHA256",
                credentials.apiSecret.toByteArray(UTF_8),
                signPayload.toByteArray(UTF_8)
            ),
            Base64.NO_WRAP
        )
        val response = requestJson(
            url = "https://www.okx.com$path",
            headers = mapOf(
                "OK-ACCESS-KEY" to credentials.apiKey,
                "OK-ACCESS-SIGN" to signature,
                "OK-ACCESS-TIMESTAMP" to timestampText,
                "OK-ACCESS-PASSPHRASE" to credentials.passphrase.orEmpty()
            )
        )
        if (response.optString("code") != "0") {
            throw CryptoApiException("OKX rejected the request. Check the API key, passphrase, and read-only permissions.")
        }
        val timestamp = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val data = response.optJSONArray("data") ?: JSONArray()
        for (accountIndex in 0 until data.length()) {
            val account = data.optJSONObject(accountIndex) ?: continue
            val details = account.optJSONArray("details") ?: continue
            for (detailIndex in 0 until details.length()) {
                val detail = details.optJSONObject(detailIndex) ?: continue
                addBalance(
                    CryptoExchange.OKX,
                    detail.optString("ccy"),
                    detail.optString("eq").toBigDecimalOrNull() ?: BigDecimal.ZERO,
                    timestamp,
                    rows
                )
            }
        }
        return rows
    }

    private fun fetchCoinbase(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val path = "/api/v3/brokerage/accounts?limit=250"
        val jwt = createCoinbaseJwt(credentials, "/api/v3/brokerage/accounts")
        val response = requestJson(
            url = "https://api.coinbase.com$path",
            headers = mapOf("Authorization" to "Bearer $jwt")
        )
        val timestamp = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val accounts = response.optJSONArray("accounts") ?: JSONArray()
        for (index in 0 until accounts.length()) {
            val account = accounts.optJSONObject(index) ?: continue
            val currencyField = account.opt("currency")
            val asset = when (currencyField) {
                is JSONObject -> currencyField.optString("code")
                is String -> currencyField
                else -> ""
            }
            val total = account.optJSONObject("balance")?.optString("value")?.toBigDecimalOrNull()
            val available = account.optJSONObject("available_balance")?.optString("value")
                ?.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val hold = account.optJSONObject("hold")?.optString("value")
                ?.toBigDecimalOrNull() ?: BigDecimal.ZERO
            addBalance(
                CryptoExchange.COINBASE,
                asset,
                total ?: (available + hold),
                timestamp,
                rows
            )
        }
        return rows
    }

    private fun createCoinbaseJwt(credentials: CryptoApiCredentials, requestPath: String): String {
        val now = System.currentTimeMillis() / 1_000L
        val header = JSONObject()
            .put("alg", "ES256")
            .put("kid", credentials.apiKey)
            .put("nonce", UUID.randomUUID().toString())
        val payload = JSONObject()
            .put("sub", credentials.apiKey)
            .put("iss", "cdp")
            .put("nbf", now)
            .put("exp", now + 120)
            .put("uri", "GET api.coinbase.com$requestPath")
        val signingInput = "${base64Url(header.toString().toByteArray(UTF_8))}." +
            base64Url(payload.toString().toByteArray(UTF_8))
        val privateKey = parseCoinbasePrivateKey(credentials.apiSecret)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(signingInput.toByteArray(UTF_8))
        val joseSignature = derEcdsaToJose(signer.sign())
        return "$signingInput.${base64Url(joseSignature)}"
    }

    private fun parseCoinbasePrivateKey(pemValue: String): java.security.PrivateKey {
        val pem = pemValue.replace("\\n", "\n").trim()
        val isSec1 = pem.contains("BEGIN EC PRIVATE KEY")
        val encoded = pem
            .replace(Regex("-----BEGIN [^-]+-----"), "")
            .replace(Regex("-----END [^-]+-----"), "")
            .filterNot(Char::isWhitespace)
        val keyBytes = Base64.decode(encoded, Base64.DEFAULT)
        val pkcs8Bytes = if (isSec1) wrapSec1EcKey(keyBytes) else keyBytes
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
    }

    /** Wrap a SEC1 P-256 EC private key in the PKCS#8 structure expected by Android KeyFactory. */
    private fun wrapSec1EcKey(sec1: ByteArray): ByteArray {
        val algorithmIdentifier = hexBytes("301306072a8648ce3d020106082a8648ce3d030107")
        val version = byteArrayOf(0x02, 0x01, 0x00)
        val privateKeyOctets = derValue(0x04, sec1)
        val sequence = version + algorithmIdentifier + privateKeyOctets
        return derValue(0x30, sequence)
    }

    private fun derEcdsaToJose(der: ByteArray): ByteArray {
        var offset = 0
        require(der[offset++].toInt() == 0x30) { "Invalid ECDSA signature" }
        val sequenceLength = readDerLength(der, offset).also { offset = it.second }.first
        require(sequenceLength <= der.size - offset) { "Invalid ECDSA signature" }
        require(der[offset++].toInt() == 0x02) { "Invalid ECDSA signature" }
        val rLength = readDerLength(der, offset).also { offset = it.second }.first
        val r = der.copyOfRange(offset, offset + rLength)
        offset += rLength
        require(der[offset++].toInt() == 0x02) { "Invalid ECDSA signature" }
        val sLength = readDerLength(der, offset).also { offset = it.second }.first
        val s = der.copyOfRange(offset, offset + sLength)
        return fixedSizeInteger(r) + fixedSizeInteger(s)
    }

    private fun fixedSizeInteger(value: ByteArray): ByteArray {
        val unsigned = value.dropWhile { it == 0.toByte() }.toByteArray()
        require(unsigned.size <= P256_COORDINATE_BYTES) { "Invalid P-256 signature" }
        return ByteArray(P256_COORDINATE_BYTES - unsigned.size) + unsigned
    }

    private fun readDerLength(bytes: ByteArray, start: Int): Pair<Int, Int> {
        val first = bytes[start].toInt() and 0xff
        if (first < 0x80) return first to (start + 1)
        val lengthBytes = first and 0x7f
        require(lengthBytes in 1..2 && start + lengthBytes < bytes.size) { "Invalid DER length" }
        var value = 0
        for (index in 1..lengthBytes) value = (value shl 8) or (bytes[start + index].toInt() and 0xff)
        return value to (start + lengthBytes + 1)
    }

    private fun derValue(tag: Int, bytes: ByteArray): ByteArray =
        byteArrayOf(tag.toByte()) + derLength(bytes.size) + bytes

    private fun derLength(size: Int): ByteArray = when {
        size < 0x80 -> byteArrayOf(size.toByte())
        size <= 0xff -> byteArrayOf(0x81.toByte(), size.toByte())
        else -> byteArrayOf(0x82.toByte(), (size shr 8).toByte(), size.toByte())
    }

    private fun hexBytes(value: String): ByteArray = value
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    private fun addBalance(
        exchange: CryptoExchange,
        assetText: String,
        amount: BigDecimal,
        timestamp: Long,
        into: MutableList<CryptoBalance>
    ) {
        val asset = assetText.trim().uppercase()
        if (asset.isBlank() || amount.signum() <= 0) return
        into += CryptoBalance(
            exchangeCode = exchange.code,
            exchangeName = exchange.displayName,
            asset = asset,
            amount = amount.stripTrailingZeros().toPlainString(),
            asOfEpochMs = timestamp
        )
    }

    private fun normalizeKrakenAsset(asset: String): String {
        val code = asset.substringBefore('.').uppercase()
        return when (code) {
            "XXBT", "XBT" -> "BTC"
            "XETH" -> "ETH"
            "XXDG", "XDG" -> "DOGE"
            "ZUSD" -> "USD"
            "ZEUR" -> "EUR"
            "ZGBP" -> "GBP"
            "ZCAD" -> "CAD"
            "ZAUD" -> "AUD"
            "ZJPY" -> "JPY"
            else -> code
        }
    }

    private fun binanceJsonObject(
        path: String,
        query: Map<String, String>,
        credentials: CryptoApiCredentials
    ): JSONObject = binanceJsonValue(path, query, credentials) as? JSONObject
        ?: throw CryptoApiException("Binance returned an unexpected account-data response.")

    private fun binanceJsonArray(
        path: String,
        query: Map<String, String>,
        credentials: CryptoApiCredentials
    ): JSONArray = binanceJsonValue(path, query, credentials) as? JSONArray
        ?: throw CryptoApiException("Binance returned an unexpected history response. Check the key's read permission.")

    private fun binanceEnvelopeArray(
        path: String,
        query: Map<String, String>,
        credentials: CryptoApiCredentials
    ): BinanceEnvelopeArray {
        val response = binanceJsonObject(path, query, credentials)
        val code = response.optString("code")
        if (code.isNotBlank() && code != "000000") {
            throw CryptoApiException("Binance did not authorize this history request. Check the key's read permissions and Binance Pay/Fiat access.")
        }
        if (response.has("success") && !response.optBoolean("success")) {
            throw CryptoApiException("Binance did not return this history. Check the key's read permissions and Fiat/Pay access.")
        }
        val data = response.optJSONArray("data")
            ?: throw CryptoApiException("Binance returned an unexpected history response.")
        return BinanceEnvelopeArray(data, response.optInt("total", data.length()))
    }

    private fun binanceJsonValue(
        path: String,
        query: Map<String, String>,
        credentials: CryptoApiCredentials
    ): Any {
        val parameters = LinkedHashMap(query)
        if ("recvWindow" !in parameters) parameters["recvWindow"] = "5000"
        parameters["timestamp"] = System.currentTimeMillis().toString()
        val encodedQuery = parameters.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, UTF_8.name())}=${URLEncoder.encode(value, UTF_8.name())}"
        }
        val signature = hmacHex(
            "HmacSHA256",
            credentials.apiSecret.toByteArray(UTF_8),
            encodedQuery.toByteArray(UTF_8)
        )
        return requestJsonValue(
            url = "https://api.binance.com$path?$encodedQuery&signature=$signature",
            headers = mapOf("X-MBX-APIKEY" to credentials.apiKey)
        )
    }

    private fun requestJson(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null
    ): JSONObject = requestJsonValue(url, method, headers, body) as? JSONObject
        ?: throw CryptoApiException("Exchange returned an unexpected account-data response.")

    private fun requestJsonValue(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null
    ): Any {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
            if (body != null) doOutput = true
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toByteArray(UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = when (status) {
                    401, 403 -> "Exchange rejected the API key. Check that it is valid, read-only, and allowed from this network."
                    429 -> "The exchange is rate-limiting requests. Wait a little and retry."
                    else -> "The exchange could not return account data (HTTP $status). Verify the API key settings and try again."
                }
                throw CryptoApiException(message)
            }
            val value = JSONTokener(responseText).nextValue()
            if (value !is JSONObject && value !is JSONArray) {
                throw CryptoApiException("Exchange returned an unexpected response format.")
            }
            return value
        } finally {
            connection.disconnect()
        }
    }

    private fun hmac(algorithm: String, key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance(algorithm)
        mac.init(SecretKeySpec(key, algorithm))
        return mac.doFinal(data)
    }

    private fun hmacHex(algorithm: String, key: ByteArray, data: ByteArray): String =
        hmac(algorithm, key, data).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun base64Url(value: ByteArray): String =
        Base64.encodeToString(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private data class SourceFetchResult(
        val transactions: List<CryptoTransaction>,
        val truncated: Boolean = false
    )

    private data class BinanceEnvelopeArray(
        val data: JSONArray,
        val total: Int
    )

    private companion object {
        val UTF_8 = StandardCharsets.UTF_8
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 25_000
        const val P256_COORDINATE_BYTES = 32
        const val BINANCE_HISTORY_SOURCE_COUNT = 7
        const val BINANCE_WALLET_PAGE_SIZE = 1_000
        const val MAX_OFFSET_PAGES = 10
        const val BINANCE_FIAT_PAGE_SIZE = 500
        const val MAX_FIAT_PAYMENT_PAGES = 20
        const val BINANCE_PAY_PAGE_SIZE = 100
        const val BINANCE_PAY_HISTORY_MONTHS = 18
        const val BINANCE_MAX_TIME_WINDOW_MS = 90L * 24 * 60 * 60 * 1_000 - 1
        const val BINANCE_FIAT_WINDOW_MS = BINANCE_MAX_TIME_WINDOW_MS
    }
}

data class CryptoActivityFetchResult(
    val transactions: List<CryptoTransaction>,
    val failedSources: List<String>,
    val truncatedSources: List<String>,
    val successfulSources: Int,
    val attemptedSources: Int
)

class CryptoApiException(val userMessage: String) : Exception(userMessage)
