package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import java.math.BigDecimal
import java.util.Locale

/**
 * Conservative parser for explicit per-asset balance rows in exchange emails.
 * Transaction amounts are deliberately ignored unless the message identifies itself as a
 * balance, portfolio, asset, or wallet summary. Unknown/ambiguous formats are not guessed.
 */
object CryptoBalanceEmailParser {
    private val balanceContext = Regex(
        "\\b(balance|balances|portfolio|asset summary|account value|total assets|wallet summary)\\b",
        RegexOption.IGNORE_CASE
    )

    // Restrict matches to recognizable crypto tickers so labels, dates, and account IDs are
    // not accidentally presented as holdings. XBT is normalized to BTC for Kraken messages.
    private val assets = listOf(
        "USDT", "USDC", "BUSD", "FDUSD", "TUSD", "WBTC", "MATIC", "PENDLE", "SHIB",
        "DOGE", "AVAX", "LINK", "ATOM", "HBAR", "PEPE", "FET", "RNDR", "INJ", "SUI",
        "APT", "NEAR", "FIL", "AAVE", "COMP", "MKR", "SNX", "CRV", "LDO", "IMX",
        "ARB", "OP", "TON", "TRX", "DOT", "LTC", "BCH", "XLM", "ETC", "ADA",
        "SOL", "XRP", "BNB", "ETH", "BTC", "XBT", "UNI", "ICP", "KAS", "MANA",
        "SAND", "AXS", "GRT", "XTZ", "ALGO", "VET", "THETA", "RUNE", "SEI", "TIA",
        "WIF", "JUP", "ENA", "ZEC", "DASH", "XMR", "XDC", "OKB", "KCS", "CRO",
        "EOS", "KAVA", "CHZ", "AR", "BTT", "FTM", "GT", "USDP", "DAI"
    ).sortedByDescending { it.length }

    private val amount = "(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]+)?"
    private val assetAlternation = assets.joinToString("|")
    private val codeFirst = Regex(
        "^\\s*(?:[-*•]\\s*)?($assetAlternation)\\s*(?:(?:TOTAL|BALANCE|AVAILABLE|FREE|LOCKED)\\s*){0,2}[:|=\\t ]+($amount)\\s*(?:($assetAlternation))?\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val amountFirst = Regex(
        "^\\s*(?:[-*•]\\s*)?($amount)\\s+($assetAlternation)\\s*(?:(?:TOTAL|BALANCE|AVAILABLE|FREE|LOCKED)\\s*){0,2}\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val qualifierFirst = Regex(
        "^\\s*(?:TOTAL|BALANCE|AVAILABLE|FREE|LOCKED)\\s+($assetAlternation)\\s*[:|=\\t ]+($amount)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val assetOnly = Regex(
        "^\\s*(?:(?:TOTAL|BALANCE|AVAILABLE|FREE|LOCKED)\\s+)?($assetAlternation)(?:\\s+(?:TOTAL|BALANCE|AVAILABLE|FREE|LOCKED|WALLET)){0,2}\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val amountOnly = Regex("^\\s*($amount)\\s*$")

    fun parse(email: ExchangeEmail): List<CryptoBalance> {
        val exchange = CryptoExchange.fromSender(email.sender) ?: return emptyList()
        val text = toPlainText(email.body)
        if (!balanceContext.containsMatchIn(email.subject) && !balanceContext.containsMatchIn(text)) {
            return emptyList()
        }

        val lines = text.lineSequence()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
            .toList()
        val candidates = mutableMapOf<String, Candidate>()

        fun add(assetText: String, amountText: String, context: String) {
            val asset = normalizeAsset(assetText) ?: return
            val normalizedAmount = normalizeAmount(amountText) ?: return
            val priority = when {
                context.contains("total", ignoreCase = true) ||
                    context.contains("balance", ignoreCase = true) -> 3
                context.contains("available", ignoreCase = true) -> 2
                context.contains("free", ignoreCase = true) -> 1
                else -> 0
            }
            val old = candidates[asset]
            if (old == null || priority > old.priority) {
                candidates[asset] = Candidate(normalizedAmount, priority)
            }
        }

        lines.forEachIndexed { index, line ->
            val first = codeFirst.matchEntire(line)
            if (first != null) {
                add(first.groupValues[1], first.groupValues[2], line)
                return@forEachIndexed
            }
            val second = amountFirst.matchEntire(line)
            if (second != null) {
                add(second.groupValues[2], second.groupValues[1], line)
                return@forEachIndexed
            }
            val third = qualifierFirst.matchEntire(line)
            if (third != null) {
                add(third.groupValues[1], third.groupValues[2], line)
                return@forEachIndexed
            }

            // Some email tables put the asset and amount on separate lines.
            val symbol = assetOnly.matchEntire(line)?.groupValues?.getOrNull(1)
            val nextAmount = lines.getOrNull(index + 1)?.let(amountOnly::matchEntire)?.groupValues?.getOrNull(1)
            if (symbol != null && nextAmount != null) {
                add(symbol, nextAmount, line)
                return@forEachIndexed
            }
            val previousAmount = lines.getOrNull(index - 1)?.let(amountOnly::matchEntire)?.groupValues?.getOrNull(1)
            if (symbol != null && previousAmount != null) {
                add(symbol, previousAmount, line)
            }
        }

        return candidates.map { (asset, candidate) ->
            CryptoBalance(
                exchangeCode = exchange.code,
                exchangeName = exchange.displayName,
                asset = asset,
                amount = candidate.amount,
                asOfEpochMs = email.receivedAtEpochMs
            )
        }
    }

    private fun normalizeAsset(value: String): String? {
        val normalized = value.uppercase(Locale.ROOT)
        return when {
            normalized == "XBT" -> "BTC"
            assets.contains(normalized) -> normalized
            else -> null
        }
    }

    private fun normalizeAmount(value: String): String? = runCatching {
        val parsed = BigDecimal(value.replace(",", ""))
        if (parsed.signum() < 0) null
        else parsed.stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
    }.getOrNull()

    private fun toPlainText(source: String): String = source
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(?:tr|p|div|li|h[1-6]|table|section)\\s*>"), "\n")
        .replace(Regex("(?s)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&#160;", " ", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("\r", "\n")

    private data class Candidate(val amount: String, val priority: Int)
}
