package com.gebetabirr.ethiopia.domain.model

enum class PropFirmMetricType(val key: String) {
    BALANCE("balance"),
    EQUITY("equity"),
    PROFIT_LOSS("profit_loss"),
    PAYOUT("payout"),
    CHALLENGE_STAGE("challenge_stage"),
    CHALLENGE_PROGRESS("challenge_progress"),
    PROFIT_TARGET("profit_target"),
    TRADING_DAYS("trading_days"),
    MINIMUM_TRADING_DAYS("minimum_trading_days"),
    DAILY_LOSS_LIMIT("daily_loss_limit"),
    OVERALL_LOSS_LIMIT("overall_loss_limit"),
    CURRENT_DRAWDOWN("current_drawdown"),
    REMAINING_LOSS_ROOM("remaining_loss_room");

    companion object {
        fun fromKey(key: String): PropFirmMetricType? = entries.firstOrNull { it.key == key }
    }
}

/** A single explicitly labelled metric parsed from a prop-firm email. */
data class PropFirmMetric(
    val firmCode: String,
    val firmName: String,
    /** Hashed identifier used only to group reports; the raw account ID is never stored. */
    val accountKey: String,
    /** Masked account reference, or empty when the email did not include an account ID. */
    val accountLabel: String,
    val type: PropFirmMetricType,
    val value: String,
    val asOfEpochMs: Long
)

data class DatedPropFirmValue(
    val value: String,
    val asOfEpochMs: Long
)

data class PropFirmAccountSummary(
    val firmCode: String,
    val firmName: String,
    val accountKey: String,
    val accountLabel: String,
    val balance: DatedPropFirmValue?,
    val equity: DatedPropFirmValue?,
    val profitLoss: DatedPropFirmValue?,
    val payout: DatedPropFirmValue?,
    val challengeStage: DatedPropFirmValue?,
    val challengeProgress: DatedPropFirmValue?,
    val profitTarget: DatedPropFirmValue?,
    val tradingDays: DatedPropFirmValue?,
    val minimumTradingDays: DatedPropFirmValue?,
    val dailyLossLimit: DatedPropFirmValue?,
    val overallLossLimit: DatedPropFirmValue?,
    val currentDrawdown: DatedPropFirmValue?,
    val remainingLossRoom: DatedPropFirmValue?,
    val lastUpdatedEpochMs: Long
)
