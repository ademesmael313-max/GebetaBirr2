package com.gebetabirr.ethiopia.domain.model

import java.util.UUID

enum class TradeSide {
    LONG,
    SHORT
}

enum class TradeOutcome(val notionLabel: String?) {
    OPEN(null),
    WIN("Win"),
    LOSS("Loss"),
    BREAKEVEN("Breakeven");

    companion object {
        fun fromStorage(value: String?): TradeOutcome {
            val input = value ?: return OPEN
            return entries.firstOrNull { outcome ->
                outcome.name.equals(input, ignoreCase = true) ||
                    outcome.notionLabel?.equals(input, ignoreCase = true) == true
            } ?: OPEN
        }
    }
}

/** A local-first trade record; notionPageId is populated once the row is linked to Notion. */
data class TradeJournalEntry(
    val id: String = UUID.randomUUID().toString(),
    val symbol: String = "",
    val side: TradeSide = TradeSide.LONG,
    val tradeTimeEpochMs: Long = System.currentTimeMillis(),
    val entryPrice: Double? = null,
    val exitPrice: Double? = null,
    val lotSize: Double? = null,
    val pnl: Double? = null,
    val outcome: TradeOutcome = TradeOutcome.OPEN,
    val strategy: String? = null,
    val riskRewardRatio: String? = null,
    val psychologyTags: List<String> = emptyList(),
    val notes: String = "",
    val screenshotPaths: List<String> = emptyList(),
    val notionPageId: String? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val lastSyncedAtEpochMs: Long = 0L
)
