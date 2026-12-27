package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase

/** One firm's running result, as shown on the leaderboard. */
data class PropFirmFirmResult(
    val firmCode: String,
    val spentUsd: Double,
    val payoutsUsd: Double,
    val accountsBought: Int,
    val accountsFunded: Int,
    val accountsBreached: Int,
    /** Null when the firm has no account rows at all (marketing-only), so a rate is meaningless. */
    val passRate: Double?
) {
    val netUsd: Double get() = payoutsUsd - spentUsd
    val isProfit: Boolean get() = netUsd > 0.0

    /** Payouts as a percentage of what was paid in. 0 when nothing was spent. */
    val roiPercent: Double get() = if (spentUsd <= 0.0) 0.0 else payoutsUsd / spentUsd * 100.0

    /** Dollars paid in for each account that actually reached funding. Null when none did. */
    val costPerFundedAccount: Double?
        get() = if (accountsFunded <= 0) null else spentUsd / accountsFunded
}

/** A firm that has taken money without ever paying out, ranked by how much it took. */
data class PropFirmLossFirm(val firmCode: String, val spentUsd: Double, val accountsBought: Int)

/** Headline verdicts derived entirely from imported mail. */
data class PropFirmInsights(
    val netUsd: Double = 0.0,
    /** Net excluding firms that are still running an account, i.e. money already lost for good. */
    val firms: List<PropFirmFirmResult> = emptyList(),
    /** Overall money paid in per account that reached funding; null when none did. */
    val costPerFundedAccount: Double? = null,
    /** Firms where money went in and nothing ever came back, worst first. */
    val lossFirms: List<PropFirmLossFirm> = emptyList(),
    /** Accounts still running - their spend is committed, not yet lost. */
    val accountsInPlay: Int = 0,
    /** Largest single payout, with the firm that paid it. */
    val bestPayoutUsd: Double? = null,
    val bestPayoutFirm: String? = null
) {
    val isProfit: Boolean get() = netUsd >= 0.0
    val worstFirm: PropFirmLossFirm? get() = lossFirms.firstOrNull()
}

/** One point on the cumulative net-value curve. */
data class PropFirmEquityPoint(val at: Long, val cumulativeUsd: Double)

/** Payout-cycle rules a firm publishes, used to tell the trader when they can withdraw. */
data class PayoutRule(
    /** Days between payout requests, counted from the first funded trade. */
    val cycleDays: Int,
    /** Days the firm says it needs to process an approved request. */
    val processingDays: Int = 2,
    /** True when the firm lets VIP/scaled traders request on demand. */
    val hasOnDemandTier: Boolean = false
)

/** Where a funded account stands against its firm's payout cycle. */
enum class PayoutStanding {
    /** Not funded yet, or no date to count from - nothing to say. */
    NOT_FUNDED,

    /** The next request window is in the future. */
    WAITING,

    /** The trader can request a payout now. */
    ELIGIBLE
}

data class PropFirmPayoutWindow(
    val accountId: Long,
    val firmCode: String,
    val standing: PayoutStanding,
    /** Next date a request may be submitted, when [standing] is WAITING. */
    val nextEligibleAt: Long? = null,
    /** Earliest expected arrival once approved (nextEligibleAt + processing days). */
    val expectedArrivalAt: Long? = null,
    val daysUntilEligible: Int = 0
)

/** One calendar month's flow in and out of the prop-firm track. */
data class PropFirmMonth(
    /** First instant of the month, i.e. the bucket key. */
    val monthStart: Long,
    val spentUsd: Double,
    val payoutsUsd: Double,
    /** Purchases and resets counted here, including ones with no stated price. */
    val purchases: Int,
    /** True when a purchase in this month had no price, so [spentUsd] understates the month. */
    val spendIncomplete: Boolean = false
) {
    val netUsd: Double get() = payoutsUsd - spentUsd
    val isDown: Boolean get() = netUsd < 0.0

    /** How much more went out than came back this month. Zero when the month was not a loss. */
    val shortfallUsd: Double get() = if (netUsd < 0.0) -netUsd else 0.0
}

/** The spending picture: what each month cost, and how long the losing run has been. */
data class PropFirmSpending(
    val months: List<PropFirmMonth> = emptyList(),
    /** Consecutive most-recent months that paid out nothing at all. */
    val monthsWithoutPayout: Int = 0,
    /** Consecutive most-recent months that ended down. */
    val losingStreakMonths: Int = 0,
    /** Total shortfall across all months shown. */
    val totalShortfallUsd: Double = 0.0,
    /** The single worst month by shortfall. */
    val worstMonth: PropFirmMonth? = null
) {
    val hasMonths: Boolean get() = months.isNotEmpty()

    /** Truthful average monthly cost, over months with spend only. Null when nothing was spent. */
    val averageMonthlySpendUsd: Double?
        get() {
            val spendingMonths = months.filter { it.spentUsd > 0.0 }
            return if (spendingMonths.isEmpty()) null
            else spendingMonths.sumOf { it.spentUsd } / spendingMonths.size
        }
}

/**
 * Reads the prop-firm ledger: breakeven, per-firm results, an equity curve and payout windows.
 *
 * Everything here is pure arithmetic over the imported emails - no network, no estimation. When a
 * number cannot be known (a purchase with no stated price, an account with no funding date) it is
 * left null rather than guessed.
 */
object PropFirmAnalytics {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /** Firms' published payout cycles. Anything absent falls back to [DEFAULT_RULE]. */
    private val RULES: Map<String, PayoutRule> = mapOf(
        // "request a payout every fourteenth calendar day", 48h processing, on-demand at VIP.
        "EQUITY_EDGE" to PayoutRule(cycleDays = 14, processingDays = 2, hasOnDemandTier = true),
        // FundingPips pays on demand once funded.
        "FUNDINGPIPS" to PayoutRule(cycleDays = 0, processingDays = 2),
        "FUNDINGPIPS_ULTRA" to PayoutRule(cycleDays = 0, processingDays = 2),
        "FTMO" to PayoutRule(cycleDays = 14, processingDays = 2),
        "FUNDEDNEXT" to PayoutRule(cycleDays = 14, processingDays = 2),
        "THE5ERS" to PayoutRule(cycleDays = 14, processingDays = 2),
        "ALPHA_TRADER" to PayoutRule(cycleDays = 14, processingDays = 2),
        "ALPHA_CAPITAL_GROUP" to PayoutRule(cycleDays = 14, processingDays = 2),
        "E8_MARKETS" to PayoutRule(cycleDays = 14, processingDays = 2),
        "GOAT_FUNDED" to PayoutRule(cycleDays = 14, processingDays = 2),
        "BLUEBERRY_FUND" to PayoutRule(cycleDays = 14, processingDays = 2),
        "FUNDED_TRADING_PLUS" to PayoutRule(cycleDays = 14, processingDays = 2)
    )

    private val DEFAULT_RULE = PayoutRule(cycleDays = 14, processingDays = 2)

    fun ruleFor(firmCode: String): PayoutRule = RULES[firmCode] ?: DEFAULT_RULE

    /**
     * Breakeven, per-firm results and headline verdicts.
     *
     * Only amounts the emails actually state are counted, and unconfirmed payouts are ignored, so
     * the result never flatters the trader.
     */
    fun insights(
        accounts: List<PropFirmAccount>,
        payments: List<PropFirmPayment>
    ): PropFirmInsights {
        val spends = payments.filter {
            (it.kind == PropFirmPaymentKind.PURCHASE || it.kind == PropFirmPaymentKind.RESET) &&
                it.countsTowardFinancialTotals
        }
        val realPayouts = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT && !it.amountUnconfirmed &&
                it.countsTowardFinancialTotals
        }

        val firmCodes = (spends.map { it.firmCode } + realPayouts.map { it.firmCode } +
            accounts.map { it.firmCode }).distinct()

        val results = firmCodes.map { code ->
            val firmAccounts = accounts.filter { it.firmCode == code }
            val funded = firmAccounts.count { it.phase == PropFirmPhase.FUNDED }
            val breached = firmAccounts.count { it.status == PropFirmAccountStatus.BREACHED }
            PropFirmFirmResult(
                firmCode = code,
                spentUsd = spends.filter { it.firmCode == code }.sumOf { it.amountUsd ?: 0.0 },
                payoutsUsd = realPayouts.filter { it.firmCode == code }
                    .sumOf { it.amountUsd ?: 0.0 },
                accountsBought = spends.count { it.firmCode == code },
                accountsFunded = funded,
                accountsBreached = breached,
                passRate = if (firmAccounts.isEmpty()) null
                else funded.toDouble() / firmAccounts.size
            )
        }.filter { it.spentUsd > 0.0 || it.payoutsUsd > 0.0 || it.accountsBought > 0 }
            .sortedByDescending { it.netUsd }

        val totalSpent = results.sumOf { it.spentUsd }
        val totalPaid = results.sumOf { it.payoutsUsd }
        val fundedTotal = results.sumOf { it.accountsFunded }

        val lossFirms = results
            .filter { it.payoutsUsd == 0.0 && it.spentUsd > 0.0 }
            .sortedByDescending { it.spentUsd }
            .map { PropFirmLossFirm(it.firmCode, it.spentUsd, it.accountsBought) }

        val best = realPayouts.maxByOrNull { it.amountUsd ?: 0.0 }

        return PropFirmInsights(
            netUsd = totalPaid - totalSpent,
            firms = results,
            costPerFundedAccount = if (fundedTotal == 0) null else totalSpent / fundedTotal,
            lossFirms = lossFirms,
            accountsInPlay = accounts.count { it.status == PropFirmAccountStatus.IN_PROGRESS },
            bestPayoutUsd = best?.amountUsd,
            bestPayoutFirm = best?.firmCode
        )
    }

    /**
     * Cumulative net value over time: money out of pocket pulls the line down, payouts push it up.
     * Points are emitted one per payment so a chart can draw the exact shape of the journey.
     */
    fun equityCurve(payments: List<PropFirmPayment>): List<PropFirmEquityPoint> {
        val movements = payments
            .filter { payment ->
                payment.countsTowardFinancialTotals && when (payment.kind) {
                    PropFirmPaymentKind.PURCHASE, PropFirmPaymentKind.RESET -> true
                    PropFirmPaymentKind.PAYOUT -> !payment.amountUnconfirmed
                }
            }
            .filter { it.amountUsd != null }
            .sortedBy { it.occurredAt }

        var running = 0.0
        return movements.map { payment ->
            val amount = payment.amountUsd ?: 0.0
            running += if (payment.kind == PropFirmPaymentKind.PAYOUT) amount else -amount
            PropFirmEquityPoint(at = payment.occurredAt, cumulativeUsd = running)
        }
    }

    /**
     * When each funded account can next request a payout.
     *
     * The cycle runs from the first payout (proof the account is live), or failing that from the
     * funded-event date, or failing that the account's own last event. An account whose window has
     * already opened is [PayoutStanding.ELIGIBLE]; a firm with a 0-day cycle is always eligible
     * once funded.
     */
    fun payoutWindows(
        accounts: List<PropFirmAccount>,
        payments: List<PropFirmPayment>,
        now: Long = System.currentTimeMillis()
    ): List<PropFirmPayoutWindow> {
        val firstPayoutByAccount = payments
            .filter {
                it.kind == PropFirmPaymentKind.PAYOUT && !it.amountUnconfirmed &&
                    it.countsTowardFinancialTotals
            }
            .groupBy { it.accountRef }
            .mapValues { (_, rows) -> rows.minOf { it.occurredAt } }

        return accounts.mapNotNull { account ->
            if (account.phase != PropFirmPhase.FUNDED) return@mapNotNull null
            if (account.status == PropFirmAccountStatus.BREACHED) return@mapNotNull null

            val rule = ruleFor(account.firmCode)
            val anchor = firstPayoutByAccount[account.accountRef]
                ?: account.lastEventAt
                ?: account.openedAt
                ?: return@mapNotNull PropFirmPayoutWindow(
                    accountId = account.id,
                    firmCode = account.firmCode,
                    standing = PayoutStanding.NOT_FUNDED
                )

            if (rule.cycleDays <= 0) {
                return@mapNotNull PropFirmPayoutWindow(
                    accountId = account.id,
                    firmCode = account.firmCode,
                    standing = PayoutStanding.ELIGIBLE
                )
            }

            val next = anchor + rule.cycleDays * DAY_MS
            if (next <= now) {
                PropFirmPayoutWindow(
                    accountId = account.id,
                    firmCode = account.firmCode,
                    standing = PayoutStanding.ELIGIBLE,
                    nextEligibleAt = next,
                    expectedArrivalAt = now + rule.processingDays * DAY_MS
                )
            } else {
                val days = ((next - now + DAY_MS - 1) / DAY_MS).toInt()
                PropFirmPayoutWindow(
                    accountId = account.id,
                    firmCode = account.firmCode,
                    standing = PayoutStanding.WAITING,
                    nextEligibleAt = next,
                    expectedArrivalAt = next + rule.processingDays * DAY_MS,
                    daysUntilEligible = days
                )
            }
        }.sortedWith(
            compareBy<PropFirmPayoutWindow> { it.standing != PayoutStanding.ELIGIBLE }
                .thenBy { it.nextEligibleAt ?: Long.MAX_VALUE }
        )
    }

    /**
     * Month-by-month spend against payouts, plus the streaks nobody counts by hand.
     *
     * This is the card that answers "how much is this habit costing me per month" rather than
     * "what is my total", which is the number a trader can actually act on. Only months that had
     * activity are listed; empty months are not invented.
     */
    fun spending(payments: List<PropFirmPayment>): PropFirmSpending {
        if (payments.isEmpty()) return PropFirmSpending()

        val spends = payments.filter {
            (it.kind == PropFirmPaymentKind.PURCHASE || it.kind == PropFirmPaymentKind.RESET) &&
                it.countsTowardFinancialTotals
        }
        val payouts = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT && !it.amountUnconfirmed &&
                it.countsTowardFinancialTotals
        }

        val buckets = mutableMapOf<Long, Triple<Double, Double, Int>>()
        val incompleteMonths = mutableSetOf<Long>()

        spends.forEach { payment ->
            val key = monthStart(payment.occurredAt)
            val current = buckets[key] ?: Triple(0.0, 0.0, 0)
            // A purchase with no stated price still happened; it is counted as a purchase so the
            // month is not silently cheaper than it was.
            buckets[key] = Triple(
                current.first + (payment.amountUsd ?: 0.0),
                current.second,
                current.third + 1
            )
            if (payment.amountUsd == null) incompleteMonths += key
        }

        payouts.forEach { payment ->
            val key = monthStart(payment.occurredAt)
            val current = buckets[key] ?: Triple(0.0, 0.0, 0)
            buckets[key] = Triple(
                current.first,
                current.second + (payment.amountUsd ?: 0.0),
                current.third
            )
        }

        val months = buckets.entries
            .sortedBy { it.key }
            .map { (key, value) ->
                PropFirmMonth(
                    monthStart = key,
                    spentUsd = value.first,
                    payoutsUsd = value.second,
                    purchases = value.third,
                    spendIncomplete = key in incompleteMonths
                )
            }

        // Streaks are counted from the newest month backwards, stopping at the first exception.
        val newestFirst = months.sortedByDescending { it.monthStart }
        val monthsWithoutPayout = newestFirst.takeWhile { it.payoutsUsd <= 0.0 }.size
        val losingStreak = newestFirst.takeWhile { it.isDown }.size

        return PropFirmSpending(
            months = months,
            monthsWithoutPayout = monthsWithoutPayout,
            losingStreakMonths = losingStreak,
            totalShortfallUsd = months.sumOf { it.shortfallUsd },
            worstMonth = months.maxByOrNull { it.shortfallUsd }?.takeIf { it.shortfallUsd > 0.0 }
        )
    }

    /** First instant of the calendar month containing [epochMs], in the device time zone. */
    fun monthStart(epochMs: Long): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = epochMs
        calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
