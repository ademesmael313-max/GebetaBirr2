package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsReviewDao {

    @Query("SELECT * FROM sms_review ORDER BY timestamp DESC")
    fun getAll(): Flow<List<SmsReviewEntity>>

    @Query("SELECT * FROM sms_review ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<SmsReviewEntity>

    @Query("SELECT * FROM sms_review WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SmsReviewEntity?

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM sms_review
            WHERE body = :body
              AND ABS(timestamp - :timestamp) <= :maxTimestampDifference
              AND (
                  (:bankCode IS NOT NULL AND suggestedBankCode = :bankCode)
                  OR (suggestedBankCode IS NULL AND sender = :sender)
              )
        )
    """)
    suspend fun hasDuplicate(
        sender: String,
        bankCode: String?,
        body: String,
        timestamp: Long,
        maxTimestampDifference: Long
    ): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: SmsReviewEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restore(item: SmsReviewEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreAll(items: List<SmsReviewEntity>): List<Long>

    @Query("DELETE FROM sms_review WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sms_review WHERE body = :body AND ABS(timestamp - :timestamp) <= 5000")
    suspend fun deleteMatching(body: String, timestamp: Long)

    @Query("DELETE FROM sms_review")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM sms_review")
    suspend fun getCount(): Int
}
