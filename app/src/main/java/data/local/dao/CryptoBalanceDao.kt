package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CryptoBalanceDao {
    @Query("SELECT * FROM crypto_balances ORDER BY exchangeName ASC, asset ASC")
    fun observeAll(): Flow<List<CryptoBalanceEntity>>

    @Query("SELECT * FROM crypto_balances")
    suspend fun getAllOnce(): List<CryptoBalanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(balances: List<CryptoBalanceEntity>)

    @Query("DELETE FROM crypto_balances WHERE exchangeCode = :exchangeCode")
    suspend fun deleteForExchange(exchangeCode: String)

    @Transaction
    suspend fun replaceForExchange(exchangeCode: String, balances: List<CryptoBalanceEntity>) {
        deleteForExchange(exchangeCode)
        if (balances.isNotEmpty()) upsertAll(balances)
    }

    @Query("DELETE FROM crypto_balances")
    suspend fun clearAll()
}
