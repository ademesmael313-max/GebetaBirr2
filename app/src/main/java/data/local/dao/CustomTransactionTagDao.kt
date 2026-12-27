package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.CustomTransactionTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomTransactionTagDao {

    @Query("SELECT * FROM custom_transaction_tags ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeAll(): Flow<List<CustomTransactionTagEntity>>

    @Query("SELECT * FROM custom_transaction_tags ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun getAll(): List<CustomTransactionTagEntity>

    @Query("SELECT * FROM custom_transaction_tags WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CustomTransactionTagEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM custom_transaction_tags WHERE name = :name COLLATE NOCASE)")
    suspend fun hasName(name: String): Boolean

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM custom_transaction_tags
            WHERE name = :name COLLATE NOCASE AND id != :excludedId
        )
    """)
    suspend fun hasOtherName(name: String, excludedId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tag: CustomTransactionTagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tags: List<CustomTransactionTagEntity>)

    @Query("UPDATE custom_transaction_tags SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String): Int

    /** Deleted custom categories are detached so their history remains valid as Uncategorized. */
    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryFromTransactions(categoryId: String): Int

    @Query("DELETE FROM custom_transaction_tags WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM custom_transaction_tags")
    suspend fun deleteAll()
}
