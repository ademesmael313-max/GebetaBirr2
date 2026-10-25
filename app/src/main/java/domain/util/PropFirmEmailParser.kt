package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import com.gebetabirr.ethiopia.domain.model.PropFirm
import com.gebetabirr.ethiopia.domain.model.PropFirmMetric
import com.gebetabirr.ethiopia.domain.model.PropFirmMetricType
import java.security.MessageDigest
import java.util.Locale

/**
 * Conservative parser for explicitly labelled prop-firm account metrics. Unknown or ambiguous
 * values are omitted rather than inferred from deposits, trades, or challenge targets.
 */
object PropFirmEmailParser {
    private val numericValue = Regex(
        "(?i)(?:(?:[\u0024€£]\\s*)|(?:USD|EUR|GBP|USDT)\\s*)?[+-]?(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]+)?\\s*(?:USD|EUR|GBP|USDT|%)?"
    )
    private val accountId = Regex(
        "(?i)\\b(?:(?:trading\\s+)?account|login)\\s*(?:id|number|no\\.?|#)\\s*[:=#-]?\\s*([A-Z0-9][A-Z0-9-]{3,})\\b"
    )
    private val balanceLabel = Regex("(?i)\\b(?:(?:current|account|trading)\\s+)?balance\\b")
    private val balanceExclude = Regex("(?i)\\b(?:starting|initial|target|minimum)\\s+balance\\b")
    private val equityLabel = Regex("(?i)\\b(?:account\\s+)?equity\\b")
    private val equityExclude = Regex("(?i)\\b(?:target|objective|initial|starting)\\b")
    private val profitLabel = Regex("(?i)\\b(?:net\\s+)?(?:profit(?:\\s*(?:/|and|&)\\s*loss)?|p\\s*&\\s*l|p\\s*/\\s*l|pnl)\\b")
    private val profitExclude = Regex("(?i)\\b(?:target|objective)\\b")
    private val payoutLabel = Regex("(?i)\\b(?:payout|withdrawal)(?:\\s+(?:amount|request|processed))?\\b")
    private val profitTargetLabel = Regex("(?i)\\b(?:profit\\s+(?:target|objective)|(?:target|objective)\\s+profit)\\b")
    private val challengeProgressLabel = Regex(
        "(?i)\\b(?:(?:(?:challenge|phase|step|evaluation)\\s+(?:objective\\s+)?(?:progress|completion))|(?:objective\\s+progress)|(?:progress|completion)\\s+(?:(?:for|of|on|towards?)\\s+)?(?:the\\s+)?(?:challenge|phase|step|evaluation))\\b"
    )
    private val challengeProgressValue = Regex("(?i)\\b\\d+(?:\\.\\d+)?\\s*%|\\b\\d+\\s*(?:/|out of|of)\\s*\\d+\\b")
    private val dailyLossLimitLabel = Regex(
        "(?i)\\b(?:max(?:imum)?\\s+daily\\s+(?:loss|drawdown)(?:\\s+limit)?|daily\\s+(?:loss|drawdown)\\s+limit)\\b"
    )
    private val overallLossLimitLabel = Regex(
        "(?i)\\b(?:max(?:imum)?\\s+(?:overall\\s+)?loss(?:\\s+limit)?|overall\\s+loss\\s+limit|max(?:imum)?\\s+(?:overall\\s+)?drawdown(?:\\s+limit)?)\\b"
    )
    private val currentDrawdownLabel = Regex("(?i)\\b(?:current\\s+)?drawdown(?:\\s+(?:used|amount))?\\b")
    private val nonCurrentDrawdown = Regex("(?i)\\b(?:max|maximum|daily|overall|limit|remaining|target|objective|initial)\\b")
    private val remainingLossRoomLabel = Regex(
        "(?i)\\b(?:(?:remaining|available)\\s+(?:daily\\s+)?(?:loss|drawdown)(?:\\s+(?:room|limit))?|(?:daily\\s+)?(?:loss|drawdown)\\s+(?:remaining|left|room))\\b"
    )
    private val minimumTradingDaysLabel = Regex("(?i)\\bminimum\\s+trading\\s+days?\\b")
    private val tradingDaysLabel = Regex("(?i)\\btrading\\s+days?\\b")
    private val tradingDaysValue = Regex("(?i)\\b\\d+\\s*(?:/|out of|of)\\s*\\d+\\b|\\b\\d+(?:\\.\\d+)?\\s*days?\\b|\\b\\d+\\b")
    private val stageCue = Regex("(?i)\\b(?:challenge|stage|phase|step|status|evaluation|verification|funded)\\b")
    private val stageValue = Regex(
        "(?i)\\b(?:challenge(?:\\s+phase)?|phase|stage|step)\\s*(?:1|2|3|one|two|three)\\b|\\b(?:evaluation|verification|funded(?:\\s+account)?|passed|failed|active|combine|express)\\b"
    )

    fun parse(email: ExchangeEmail): List<PropFirmMetric> {
        val firm = PropFirm.fromEmail(email) ?: return emptyList()
        val text = toPlainText(email.body.take(MAX_BODY_CHARS))
        val lines = text.lineSequence()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter(String::isNotBlank)
            .toList()
        if (lines.isEmpty()) return emptyList()

        val fullText = "${email.subject}\n$text"
        val rawAccountId = accountId.find(fullText)?.groupValues?.getOrNull(1)
        // Without an explicit account ID, keep each email separate rather than merging metrics
        // from potentially different accounts into one invented account summary.
        val accountKey = accountKey(
            firm.code,
            rawAccountId ?: "unidentified:${email.receivedAtEpochMs}:${email.subject}"
        )
        val accountLabel = rawAccountId?.takeLast(4)?.let { "•••• $it" }.orEmpty()
        val metrics = listOfNotNull(
            findLabeledValue(lines, balanceLabel, balanceExclude)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.BALANCE, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, equityLabel, equityExclude)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.EQUITY, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, profitLabel, profitExclude)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.PROFIT_LOSS, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, payoutLabel)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.PAYOUT, email.receivedAtEpochMs
            ),
            findStage(lines)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.CHALLENGE_STAGE, email.receivedAtEpochMs
            ),
            findChallengeProgress(lines)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.CHALLENGE_PROGRESS, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, profitTargetLabel)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.PROFIT_TARGET, email.receivedAtEpochMs
            ),
            findTradingDays(lines)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.TRADING_DAYS, email.receivedAtEpochMs
            ),
            findMinimumTradingDays(lines)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.MINIMUM_TRADING_DAYS, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, dailyLossLimitLabel)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.DAILY_LOSS_LIMIT, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, overallLossLimitLabel)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.OVERALL_LOSS_LIMIT, email.receivedAtEpochMs
            ),
            findCurrentDrawdown(lines)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.CURRENT_DRAWDOWN, email.receivedAtEpochMs
            ),
            findLabeledValue(lines, remainingLossRoomLabel)?.asMetric(
                firm, accountKey, accountLabel, PropFirmMetricType.REMAINING_LOSS_ROOM, email.receivedAtEpochMs
            )
        )
        return metrics
    }

    private fun findLabeledValue(
        lines: List<String>,
        label: Regex,
        exclude: Regex? = null
    ): String? {
        lines.forEachIndexed { index, line ->
            if (!label.containsMatchIn(line) || exclude?.containsMatchIn(line) == true) {
                return@forEachIndexed
            }
            val match = label.find(line) ?: return@forEachIndexed
            val suffix = line.substring(match.range.last + 1)
            numericValue.find(suffix)?.value?.let { return cleanValue(it) }
            lines.getOrNull(index + 1)?.let(numericValue::find)?.value?.let { return cleanValue(it) }
        }
        return null
    }

    private fun findCurrentDrawdown(lines: List<String>): String? = findLabeledValue(
        lines,
        currentDrawdownLabel,
        nonCurrentDrawdown
    )

    private fun findTradingDays(lines: List<String>): String? =
        findTradingDays(lines, tradingDaysLabel, skipMinimumDays = true)

    private fun findMinimumTradingDays(lines: List<String>): String? =
        findTradingDays(lines, minimumTradingDaysLabel, skipMinimumDays = false)

    private fun findTradingDays(
        lines: List<String>,
        label: Regex,
        skipMinimumDays: Boolean
    ): String? {
        lines.forEachIndexed { index, line ->
            if (skipMinimumDays && minimumTradingDaysLabel.containsMatchIn(line)) {
                return@forEachIndexed
            }
            val match = label.find(line) ?: return@forEachIndexed
            val suffix = line.substring(match.range.last + 1)
            tradingDaysValue.find(suffix)?.value?.let { return cleanValue(it) }
            lines.getOrNull(index + 1)?.let(tradingDaysValue::find)?.value?.let { return cleanValue(it) }
        }
        return null
    }

    private fun findChallengeProgress(lines: List<String>): String? {
        lines.forEachIndexed { index, line ->
            val match = challengeProgressLabel.find(line) ?: return@forEachIndexed
            val suffix = line.substring(match.range.last + 1)
            challengeProgressValue.find(suffix)?.value?.let { return cleanValue(it) }
            lines.getOrNull(index + 1)?.let(challengeProgressValue::find)?.value?.let { return cleanValue(it) }
        }
        return null
    }

    private fun findStage(lines: List<String>): String? {
        lines.forEach { line ->
            if (!stageCue.containsMatchIn(line)) return@forEach
            stageValue.find(line)?.value?.let { return cleanValue(it) }
        }
        return null
    }

    private fun String.asMetric(
        firm: PropFirm,
        accountKey: String,
        accountLabel: String,
        type: PropFirmMetricType,
        asOfEpochMs: Long
    ) = PropFirmMetric(
        firmCode = firm.code,
        firmName = firm.displayName,
        accountKey = accountKey,
        accountLabel = accountLabel,
        type = type,
        value = this,
        asOfEpochMs = asOfEpochMs
    )

    private fun accountKey(firmCode: String, accountIdentity: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$firmCode:${accountIdentity.lowercase(Locale.ROOT)}".toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { byte -> "%02x".format(Locale.ROOT, byte.toInt() and 0xff) }
    }

    private fun cleanValue(value: String): String = value.trim().replace(Regex("\\s+"), " ")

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

    private const val MAX_BODY_CHARS = 20_000
}
