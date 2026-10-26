package com.gebetabirr.ethiopia.data.crypto

import android.util.Base64
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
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
 * Reads spot/account wallet balances directly from an exchange. These endpoints are read-only;
 * this client has no order, transfer, or withdrawal operations.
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

    private fun fetchBinance(credentials: CryptoApiCredentials): List<CryptoBalance> {
        val query = "recvWindow=5000&timestamp=${System.currentTimeMillis()}"
        val signature = hmacHex("HmacSHA256", credentials.apiSecret.toByteArray(UTF_8), query.toByteArray(UTF_8))
        val response = requestJson(
            url = "https://api.binance.com/api/v3/account?$query&signature=$signature",
            headers = mapOf("X-MBX-APIKEY" to credentials.apiKey)
        )
        val timestamp = System.currentTimeMillis()
        val rows = mutableListOf<CryptoBalance>()
        val balances = response.optJSONArray("balances") ?: JSONArray()
        for (index in 0 until balances.length()) {
            val item = balances.optJSONObject(index) ?: continue
            val free = item.optString("free").toBigDecimalOrNull() ?: BigDecimal.ZERO
            val locked = item.optString("locked").toBigDecimalOrNull() ?: BigDecimal.ZERO
            addBalance(CryptoExchange.BINANCE, item.optString("asset"), free + locked, timestamp, rows)
        }
        return rows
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

    private fun requestJson(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null
    ): JSONObject {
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
                    else -> "The exchange could not return balances (HTTP $status). Verify the API key settings and try again."
                }
                throw CryptoApiException(message)
            }
            return JSONObject(responseText)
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

    private companion object {
        val UTF_8 = StandardCharsets.UTF_8
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 25_000
        const val P256_COORDINATE_BYTES = 32
    }
}

class CryptoApiException(val userMessage: String) : Exception(userMessage)
