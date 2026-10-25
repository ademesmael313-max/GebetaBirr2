package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.PropFirmMetricEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PropFirmMetricDao {
    @Query("SELECT * FROM prop_firm_metrics ORDER BY firmName ASC, accountLabel ASC, asOfEpochMs DESC")
    fun observeAll(): Flow<List<PropFirmMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(metrics: List<PropFirmMetricEntity>)

    @Query("DELETE FROM prop_firm_metrics")
    suspend fun clearAll()
}
