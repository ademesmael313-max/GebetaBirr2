package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.BackupPreferenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupPreferenceDao {
    @Query("SELECT * FROM backup_preferences ORDER BY `key` ASC")
    fun observeAll(): Flow<List<BackupPreferenceEntity>>

    @Query("SELECT * FROM backup_preferences")
    suspend fun getAllOnce(): List<BackupPreferenceEntity>

    @Query("SELECT value FROM backup_preferences WHERE `key` = :key LIMIT 1")
    fun observeValue(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(preferences: List<BackupPreferenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preference: BackupPreferenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(preferences: List<BackupPreferenceEntity>)

    @Query("DELETE FROM backup_preferences WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query(
        "DELETE FROM backup_preferences WHERE `key` = :overallKey " +
            "OR substr(`key`, 1, length(:providerPrefix)) = :providerPrefix"
    )
    suspend fun deleteBudgetTargets(overallKey: String, providerPrefix: String)
}
