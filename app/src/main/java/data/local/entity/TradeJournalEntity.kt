package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import com.gebetabirr.ethiopia.domain.model.TradeSide

@Entity(
    tableName = "trading_journal_entries",
    indices = [
        Index(value = ["notionPageId"], unique = true),
        Index(value = ["tradeTimeEpochMs"])
    ]
)
data class TradeJournalEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val side: String,
    val tradeTimeEpochMs: Long,
    val entryPrice: Double?,
    val exitPrice: Double?,
    val lotSize: Double?,
    val pnl: Double?,
    val outcome: String,
    val strategy: String?,
    val riskRewardRatio: String?,
    val psychologyTags: String,
    val notes: String,
    val notionPageId: String?,
    val updatedAtEpochMs: Long,
    val lastSyncedAtEpochMs: Long,
    @ColumnInfo(defaultValue = "''") val screenshotPaths: String = ""
) {
    fun toDomain(): TradeJournalEntry = TradeJournalEntry(
        id = id,
        symbol = symbol,
        side = runCatching { TradeSide.valueOf(side) }.getOrDefault(TradeSide.LONG),
        tradeTimeEpochMs = tradeTimeEpochMs,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        lotSize = lotSize,
        pnl = pnl,
        outcome = TradeOutcome.fromStorage(outcome),
        strategy = strategy,
        riskRewardRatio = riskRewardRatio,
        psychologyTags = psychologyTags.split(TAG_SEPARATOR).filter(String::isNotBlank),
        notes = notes,
        screenshotPaths = screenshotPaths.split(TAG_SEPARATOR).filter(String::isNotBlank),
        notionPageId = notionPageId,
        updatedAtEpochMs = updatedAtEpochMs,
        lastSyncedAtEpochMs = lastSyncedAtEpochMs
    )

    companion object {
        private const val TAG_SEPARATOR = "\u001F"

        fun fromDomain(entry: TradeJournalEntry): TradeJournalEntity = TradeJournalEntity(
            id = entry.id,
            symbol = entry.symbol,
            side = entry.side.name,
            tradeTimeEpochMs = entry.tradeTimeEpochMs,
            entryPrice = entry.entryPrice,
            exitPrice = entry.exitPrice,
            lotSize = entry.lotSize,
            pnl = entry.pnl,
            outcome = entry.outcome.name,
            strategy = entry.strategy,
            riskRewardRatio = entry.riskRewardRatio,
            psychologyTags = entry.psychologyTags.joinToString(TAG_SEPARATOR),
            notes = entry.notes,
            notionPageId = entry.notionPageId,
            updatedAtEpochMs = entry.updatedAtEpochMs,
            lastSyncedAtEpochMs = entry.lastSyncedAtEpochMs,
            screenshotPaths = entry.screenshotPaths.joinToString(TAG_SEPARATOR)
        )
    }
}
