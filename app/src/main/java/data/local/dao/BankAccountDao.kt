package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {

    @Query("SELECT * FROM bank_accounts ORDER BY bankCode ASC")
    fun getAllAccounts(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts WHERE id = :id")
    fun getAccountById(id: Long): Flow<BankAccountEntity?>

    @Query("SELECT * FROM bank_accounts WHERE bankCode = :bankCode ORDER BY accountMask ASC")
    fun getAccountsByBank(bankCode: String): Flow<List<BankAccountEntity>>

    @Query("""
        SELECT * FROM bank_accounts 
        WHERE bankCode IN (
            SELECT code FROM (
                SELECT 'TELEBIRR' AS code UNION SELECT 'MPESA' UNION SELECT 'CBEBIRR' 
                UNION SELECT 'AMOLE' UNION SELECT 'KACHA' UNION SELECT 'HELLOCASH'
            )
        ) = :isWallet
        ORDER BY bankCode ASC
    """)
    fun getAccountsByCategory(isWallet: Boolean): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts WHERE bankCode = :bankCode AND accountMask = :accountMask LIMIT 1")
    suspend fun findAccount(bankCode: String, accountMask: String): BankAccountEntity?

    @Query("SELECT * FROM bank_accounts WHERE bankCode = :bankCode")
    suspend fun getAccountsByBankOnce(bankCode: String): List<BankAccountEntity>

    @Query("SELECT * FROM bank_accounts")
    suspend fun getAllAccountsOnce(): List<BankAccountEntity>

    @Query("UPDATE bank_accounts SET accountMask = :accountMask WHERE id = :id")
    suspend fun updateMask(id: Long, accountMask: String)

    @Query("DELETE FROM bank_accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: BankAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(accounts: List<BankAccountEntity>)

    @Query("DELETE FROM bank_accounts")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM bank_accounts")
    suspend fun getCount(): Int
}