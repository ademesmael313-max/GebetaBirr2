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

    @Query("SELECT COUNT(*) FROM transactions")
    fun observeTransactionChangeCount(): Flow<Int>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE linkedTransferGroupId = :groupId")
    suspend fun getTransactionsInTransferGroup(groupId: String): List<TransactionEntity>

    @Query("""
        UPDATE transactions
        SET linkedTransferGroupId = :groupId,
            isInternalTransfer = 1
        WHERE id IN (:debitId, :creditId)
          AND linkedTransferGroupId IS NULL
          AND isInternalTransfer IS NULL
    """)
    suspend fun assignTransferGroup(debitId: Long, creditId: Long, groupId: String): Int

    @Query("""
        UPDATE transactions
        SET linkedTransferGroupId = NULL,
            isInternalTransfer = 0
        WHERE linkedTransferGroupId = :groupId
    """)
    suspend fun unlinkTransferGroup(groupId: String): Int

    @Query("""
        UPDATE transactions
        SET isInternalTransfer = 0
        WHERE id IN (:debitId, :creditId)
          AND linkedTransferGroupId IS NULL
          AND isInternalTransfer IS NULL
    """)
    suspend fun markPairNotInternal(debitId: Long, creditId: Long): Int

    @Query("SELECT bankCode, counterpartyMask FROM transactions WHERE counterpartyMask IS NOT NULL")
    suspend fun getCounterpartyMasks(): List<CounterpartyMaskRow>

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

    /**
     * Re-imports enrich an existing transaction with the current parser output instead of
     * silently skipping it. A verified message also moves legacy receive-time rows to its
     * canonical event time; null or blank details preserve previously known values.
     */
    @Query("""
        UPDATE transactions
        SET timestamp = :timestamp,
            description = COALESCE(NULLIF(:description, ''), description),
            smsBody = COALESCE(NULLIF(:smsBody, ''), smsBody),
            runningBalance = COALESCE(:runningBalance, runningBalance),
            counterpartyName = COALESCE(:counterpartyName, counterpartyName),
            counterpartyMask = COALESCE(:counterpartyMask, counterpartyMask),
            accountHolderName = COALESCE(:accountHolderName, accountHolderName)
        WHERE bankCode = :bankCode
          AND accountMask = :accountMask
          AND type = :type
          AND amount = :amount
          AND smsBody = :smsBody
          AND ABS(timestamp - :timestamp) <= :maxTimestampDifference
    """)
    suspend fun updateMatching(
        bankCode: String,
        accountMask: String,
        type: String,
        amount: Double,
        timestamp: Long,
        smsBody: String,
        maxTimestampDifference: Long,
        description: String,
        runningBalance: Double?,
        counterpartyName: String?,
        counterpartyMask: String?,
        accountHolderName: String?
    ): Int

    @Query("""
        UPDATE transactions SET accountMask = :newMask
        WHERE bankCode = :bankCode AND accountMask = :oldMask
    """)
    suspend fun rewriteAccountMask(bankCode: String, oldMask: String, newMask: String)

    @Query("""
        SELECT * FROM transactions
        WHERE bankCode = :bankCode
          AND smsBody = :smsBody
          AND ABS(timestamp - :timestamp) <= :maxTimestampDifference
        ORDER BY ABS(timestamp - :timestamp) ASC
        LIMIT 1
    """)
    suspend fun findBySmsMessage(
        bankCode: String,
        smsBody: String,
        timestamp: Long,
        maxTimestampDifference: Long
    ): TransactionEntity?

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM transactions
            WHERE bankCode = :bankCode
              AND smsBody = :smsBody
              AND ABS(timestamp - :timestamp) <= :maxTimestampDifference
        )
    """)
    suspend fun hasDuplicateSmsMessage(
        bankCode: String,
        smsBody: String,
        timestamp: Long,
        maxTimestampDifference: Long
    ): Boolean

    @Query("""
        UPDATE transactions
        SET categoryId = :categoryId,
            note = :note
        WHERE id = :id
    """)
    suspend fun updateCategoryAndNote(id: Long, categoryId: String?, note: String?): Int

    @Query("""
        UPDATE transactions
        SET bankCode = :bankCode,
            accountMask = :accountMask,
            type = :type,
            amount = :amount,
            description = :description,
            counterpartyName = :counterpartyName,
            counterpartyMask = :counterpartyMask,
            accountHolderName = COALESCE(:accountHolderName, accountHolderName),
            categoryId = :categoryId,
            note = :note
        WHERE id = :id
    """)
    suspend fun updateCorrection(
        id: Long,
        bankCode: String,
        accountMask: String,
        type: String,
        amount: Double,
        description: String,
        counterpartyName: String?,
        counterpartyMask: String?,
        accountHolderName: String?,
        categoryId: String?,
        note: String?
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getCount(): Int
}

data class CounterpartyMaskRow(
    val bankCode: String,
    val counterpartyMask: String?
)
