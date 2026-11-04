package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.domain.model.MobileBalanceKind
import com.gebetabirr.ethiopia.domain.model.MobileBalanceMetric
import com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot
import com.gebetabirr.ethiopia.domain.model.MobileBalanceUnit
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MobileBalanceParser @Inject constructor() {

    /** Parses only carrier-branded, balance-related SMS; ordinary personal SMS are ignored. */
    fun parseSms(sender: String, body: String, timestamp: Long): MobileBalanceSnapshot? {
        if (!BALANCE_CONTEXT.containsMatchIn(body)) return null
        if (MOBILE_MONEY_REFERENCE.containsMatchIn(body)) return null
        val network = identifyNetwork(sender, body) ?: return null
        val transactionMessage = TRANSACTION_CONTEXT.containsMatchIn(body)
        return parseBalanceText(
            network = network,
            text = body,
            timestamp = timestamp,
            onlyBalanceSegments = transactionMessage
        )
    }

    /** Prevents unrecognized operator balance notices from falling through as M-PESA transactions. */
    fun isMobileServiceBalanceMessage(sender: String, body: String): Boolean {
        if (!BALANCE_CONTEXT.containsMatchIn(body)) return false
        val network = identifyNetwork(sender, body) ?: return false
        if (MOBILE_MONEY_REFERENCE.containsMatchIn(body)) return false
        return network == MobileNetwork.ETHIO_TELECOM ||
            MOBILE_SERVICE_CONTEXT.containsMatchIn(body)
    }

    /** The network is known for an in-app USSD response, so it need not repeat its brand name. */
    fun parseUssd(
        network: MobileNetwork,
        response: String,
        timestamp: Long
    ): MobileBalanceSnapshot? = parseBalanceText(network, response, timestamp)

    private fun parseBalanceText(
        network: MobileNetwork,
        text: String,
        timestamp: Long,
        onlyBalanceSegments: Boolean = false
    ): MobileBalanceSnapshot? {
        if (text.isBlank()) return null
        val safeText = text.take(MAX_RESPONSE_CHARS)
            .replace(USSD_CODE, " ")
        val segments = splitSegments(safeText).let { allSegments ->
            if (onlyBalanceSegments) allSegments.filter { BALANCE_CONTEXT.containsMatchIn(it) }
            else allSegments
        }
        val metrics = segments
            .mapNotNull(::parseSegment)
            .distinctBy(MobileBalanceMetric::kind)
            .take(MAX_METRICS)
        if (metrics.isEmpty()) return null
        return MobileBalanceSnapshot(
            network = network,
            metrics = metrics,
            updatedAtEpochMs = timestamp
        )
    }

    private fun splitSegments(text: String): List<String> = text
        .replace('\r', '\n')
        .split(SEGMENT_SEPARATOR)
        .map(String::trim)
        .filter(String::isNotBlank)

    private fun parseSegment(segment: String): MobileBalanceMetric? {
        val normalized = segment.lowercase(Locale.ROOT)
        if (MOBILE_MONEY_BALANCE.containsMatchIn(normalized)) return null

        val kind = when {
            DATA_CUE.containsMatchIn(normalized) -> MobileBalanceKind.DATA
            VOICE_CUE.containsMatchIn(normalized) -> MobileBalanceKind.VOICE
            SMS_CUE.containsMatchIn(normalized) -> MobileBalanceKind.SMS
            BONUS_CUE.containsMatchIn(normalized) -> MobileBalanceKind.BONUS
            AIRTIME_CUE.containsMatchIn(normalized) -> MobileBalanceKind.AIRTIME
            else -> return null
        }

        return when (kind) {
            MobileBalanceKind.AIRTIME,
            MobileBalanceKind.BONUS -> parseMoneyMetric(segment, kind)
            MobileBalanceKind.DATA -> parseQuantityMetric(segment, DATA_QUANTITY, kind)
            MobileBalanceKind.VOICE -> parseQuantityMetric(segment, VOICE_QUANTITY, kind)
            MobileBalanceKind.SMS -> parseQuantityMetric(segment, SMS_QUANTITY, kind)
        }
    }

    private fun parseMoneyMetric(segment: String, kind: MobileBalanceKind): MobileBalanceMetric? {
        val cue = (if (kind == MobileBalanceKind.BONUS) BONUS_CUE else AIRTIME_CUE)
            .find(segment.lowercase(Locale.ROOT))
        val match = MONEY_AMOUNT.findAll(segment)
            .minByOrNull { amount -> cue?.let { distance(amount.range.first, it.range.first) } ?: amount.range.first }
            ?: return null
        val rawAmount = match.groupValues[1].ifBlank { match.groupValues[2] }
            .replace(",", "")
        val amount = rawAmount.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
        return MobileBalanceMetric(kind, amount, MobileBalanceUnit.ETB)
    }

    private fun parseQuantityMetric(
        segment: String,
        pattern: Regex,
        kind: MobileBalanceKind
    ): MobileBalanceMetric? {
        val match = pattern.find(segment) ?: return null
        val amount = match.groupValues[1].replace(",", "")
            .toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return null
        val unit = when (kind) {
            MobileBalanceKind.DATA -> when (match.groupValues[2].uppercase(Locale.ROOT)) {
                "GB" -> MobileBalanceUnit.GB
                "MB" -> MobileBalanceUnit.MB
                "KB" -> MobileBalanceUnit.KB
                else -> return null
            }
            MobileBalanceKind.VOICE -> MobileBalanceUnit.MINUTES
            MobileBalanceKind.SMS -> MobileBalanceUnit.SMS
            else -> return null
        }
        return MobileBalanceMetric(kind, amount, unit)
    }

    private fun identifyNetwork(sender: String, body: String): MobileNetwork? {
        val normalizedSender = normalizeProviderText(sender)
        val normalizedBody = normalizeProviderText(body.take(400))
        val ethioSenderCode = sender.filter(Char::isDigit).let {
            it == ETHIO_TELECOM_SHORT_CODE || it == "251$ETHIO_TELECOM_SHORT_CODE" ||
                it == "00251$ETHIO_TELECOM_SHORT_CODE"
        }
        val ethioSignal = ethioSenderCode ||
            normalizedSender.contains("ethiotelecom") ||
            normalizedSender.contains("ethio telecom") ||
            normalizedBody.contains("ethiotelecom") ||
            normalizedBody.contains("ethio telecom")
        val safaricomSignal = normalizedSender.contains("safaricom") ||
            normalizedBody.contains("safaricom")

        return when {
            ethioSignal && !safaricomSignal -> MobileNetwork.ETHIO_TELECOM
            safaricomSignal && !ethioSignal -> MobileNetwork.SAFARICOM
            else -> null
        }
    }

    private fun normalizeProviderText(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun distance(first: Int, second: Int): Int = kotlin.math.abs(first - second)

    private companion object {
        const val MAX_RESPONSE_CHARS = 8_000
        const val MAX_METRICS = 6
        const val ETHIO_TELECOM_SHORT_CODE = "994"
        const val NUMBER = "(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,3})?"

        val BALANCE_CONTEXT = Regex(
            """(?i)(?:balance|bal\.?|remaining|left|ቀሪ|ሂሳብ)"""
        )
        val AIRTIME_CUE = Regex(
            """(?i)(?:airtime|main\s+(?:account|balance)|current\s+balance|available\s+balance|balance|credit|ቀሪ\s*ሂሳብ|ሂሳብ)"""
        )
        val BONUS_CUE = Regex("""(?i)(?:bonus|incentive|promotional|ጉርሻ)""")
        val DATA_CUE = Regex("""(?i)(?:data|internet|ዳታ)""")
        val VOICE_CUE = Regex("""(?i)(?:voice|minutes?|mins?\b|ደቂቃ)""")
        val SMS_CUE = Regex("""(?i)(?:sms|text\s+messages?|sms\s+messages?|መልዕክት)""")
        val MOBILE_MONEY_BALANCE = Regex(
            """(?i)(?:(?:m[ -]?pesa|mpesa|telebirr|wallet|mobile\s+money).{0,24}(?:balance|bal|ሂሳብ)|(?:balance|bal|ሂሳብ).{0,24}(?:m[ -]?pesa|mpesa|telebirr|wallet|mobile\s+money))"""
        )
        val MOBILE_MONEY_REFERENCE = Regex(
            """(?i)\b(?:m[ -]?pesa|mpesa|telebirr|wallet|mobile\s+money)\b"""
        )
        val MOBILE_SERVICE_CONTEXT = Regex(
            """(?i)(?:airtime|data|internet|voice|minutes?|mins?\b|sms|bundle|package|main\s+balance|current\s+balance|available\s+balance|ዳታ|ደቂቃ)"""
        )
        val TRANSACTION_CONTEXT = Regex(
            """(?i)\b(?:purchase|purchased|recharge|top[ -]?up|transfer|withdrawal|deposit|sent|received|payment|transaction|paid|credited|debited)\b"""
        )
        val MONEY_AMOUNT = Regex(
            """(?i)(?:ETB|Birr|ብር)\s*($NUMBER)|($NUMBER)\s*(?:ETB|Birr|ብር)"""
        )
        val DATA_QUANTITY = Regex("""(?i)($NUMBER)\s*(GB|MB|KB)\b""")
        val VOICE_QUANTITY = Regex("""(?i)($NUMBER)\s*(minutes?|mins?\b|min\b|ደቂቃ(?:ዎች)?)""")
        val SMS_QUANTITY = Regex("""(?i)($NUMBER)\s*(SMS|messages?|texts?)\b""")
        val USSD_CODE = Regex("""\*\d+(?:\*\d+)*#""")
        val SEGMENT_SEPARATOR = Regex(
            """[\n;|]+|,\s*(?=(?:airtime|balance|main|data|internet|voice|sms|bonus|current|remaining|available|new|your|you|የ|ቀሪ))|(?<=[.!?])\s+(?=(?:airtime|balance|main|data|internet|voice|sms|bonus|current|remaining|available|new|your|you|የ|ቀሪ))""",
            RegexOption.IGNORE_CASE
        )
    }
}
