package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CryptoTransactionDao {
    @Query("SELECT * FROM crypto_transactions ORDER BY timestampEpochMs DESC, transactionId DESC")
    fun observeAll(): Flow<List<CryptoTransactionEntity>>

    @Query("SELECT * FROM crypto_transactions")
    suspend fun getAllOnce(): List<CryptoTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<CryptoTransactionEntity>)

    @Query("DELETE FROM crypto_transactions")
    suspend fun clearAll()
}
