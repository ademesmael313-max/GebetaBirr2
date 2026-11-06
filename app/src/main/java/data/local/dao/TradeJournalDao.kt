package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.TradeJournalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeJournalDao {
    @Query("SELECT * FROM trading_journal_entries ORDER BY tradeTimeEpochMs DESC, updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<TradeJournalEntity>>

    @Query("SELECT * FROM trading_journal_entries ORDER BY tradeTimeEpochMs DESC, updatedAtEpochMs DESC")
    suspend fun getAll(): List<TradeJournalEntity>

    @Query("SELECT * FROM trading_journal_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TradeJournalEntity?

    @Query("SELECT * FROM trading_journal_entries WHERE notionPageId = :pageId LIMIT 1")
    suspend fun getByNotionPageId(pageId: String): TradeJournalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TradeJournalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<TradeJournalEntity>)

    @Query("UPDATE trading_journal_entries SET notionPageId = NULL, lastSyncedAtEpochMs = 0")
    suspend fun clearNotionLinks()

    @Query("DELETE FROM trading_journal_entries")
    suspend fun clearAll()
}
