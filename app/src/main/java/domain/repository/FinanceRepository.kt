package com.gebetabirr.ethiopia.domain.repository

import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {

    fun getAllAccounts(): Flow<List<BankAccount>>

    fun getAccountsByCategory(isWallet: Boolean): Flow<List<BankAccount>>

    fun getAccountById(id: Long): Flow<BankAccount?>

    fun getAccountsByBank(bankCode: String): Flow<List<BankAccount>>

    fun getAllTransactions(): Flow<List<BankTransaction>>

    fun getTransactionsByBank(bankCode: String): Flow<List<BankTransaction>>

    fun getTransactionsByAccount(bankCode: String, accountMask: String): Flow<List<BankTransaction>>

    suspend fun processParsedSms(parsed: ParsedSms)

    /** Collapses duplicate/placeholder account rows and re-points their transactions. */
    suspend fun repairAccounts()

    suspend fun upsertAccount(account: BankAccount)

    suspend fun insertTransaction(transaction: BankTransaction)

    suspend fun deleteAllData()

    suspend fun getTransactionCount(): Int

    suspend fun getAccountCount(): Int

    /** One-shot snapshot of the stored accounts (used by the SMS import). */
    suspend fun getAccountSnapshot(): List<BankAccount>
}