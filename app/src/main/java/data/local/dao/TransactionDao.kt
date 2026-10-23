package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun getAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE bankCode = :bankCode ORDER BY timestamp DESC")
    fun getTransactionsByBank(bankCode: String): Flow<List<TransactionEntity>>

    @Query("""
        SELECT * FROM transactions 
        WHERE bankCode = :bankCode AND accountMask = :accountMask 
        ORDER BY timestamp DESC
    """)
    fun getTransactionsByAccount(
        bankCode: String,
        accountMask: String
    ): Flow<List<TransactionEntity>>

    @Query("""
        SELECT COUNT(*) FROM transactions
        WHERE bankCode = :bankCode
          AND accountMask = :accountMask
          AND type = :type
          AND amount = :amount
          AND timestamp = :timestamp
    """)
    suspend fun countMatching(
        bankCode: String,
        accountMask: String,
        type: String,
        amount: Double,
        timestamp: Long
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getCount(): Int
}