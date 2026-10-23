package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceRepositoryImpl @Inject constructor(
    private val accountDao: BankAccountDao,
    private val transactionDao: TransactionDao
) : FinanceRepository {

    override fun getAllAccounts(): Flow<List<BankAccount>> =
        accountDao.getAllAccounts().map { list -> list.map { it.toDomain() } }

    override fun getAccountsByCategory(isWallet: Boolean): Flow<List<BankAccount>> =
        accountDao.getAllAccounts().map { list ->
            list.filter { entity ->
                val isW = BankRegistry.walletCodes.contains(entity.bankCode)
                isW == isWallet
            }.map { it.toDomain() }
        }

    override fun getAccountById(id: Long): Flow<BankAccount?> =
        accountDao.getAccountById(id).map { it?.toDomain() }

    override fun getAccountsByBank(bankCode: String): Flow<List<BankAccount>> =
        accountDao.getAccountsByBank(bankCode).map { list -> list.map { it.toDomain() } }

    override fun getAllTransactions(): Flow<List<BankTransaction>> =
        transactionDao.getAllTransactions().map { list -> list.map { it.toDomain() } }

    override fun getTransactionsByBank(bankCode: String): Flow<List<BankTransaction>> =
        transactionDao.getTransactionsByBank(bankCode).map { list -> list.map { it.toDomain() } }

    override fun getTransactionsByAccount(bankCode: String, accountMask: String): Flow<List<BankTransaction>> =
        transactionDao.getTransactionsByAccount(bankCode, accountMask).map { list -> list.map { it.toDomain() } }

    override suspend fun processParsedSms(parsed: ParsedSms) {
        val existing = accountDao.findAccount(parsed.bankCode, parsed.accountMask)

        // The balance shown for an account must come from the MOST RECENT SMS that
        // carries a balance. Scanning the inbox walks over older messages too, so a
        // stale message must never overwrite a fresher balance.
        if (parsed.balance != null) {
            val isNewer = existing == null || parsed.timestamp >= existing.lastUpdated
            if (isNewer) {
                val entity = BankAccountEntity(
                    id = existing?.id ?: 0L,
                    bankCode = parsed.bankCode,
                    accountMask = parsed.accountMask,
                    balance = parsed.balance,
                    lastUpdated = parsed.timestamp
                )
                accountDao.upsert(entity)
            }
        }

        if (parsed.transactionType != null && parsed.transactionAmount != null) {
            // Re-scanning the inbox must not duplicate the same SMS as a new transaction.
            val alreadyStored = transactionDao.countMatching(
                bankCode = parsed.bankCode,
                accountMask = parsed.accountMask,
                type = parsed.transactionType.name,
                amount = parsed.transactionAmount,
                timestamp = parsed.timestamp
            ) > 0
            if (!alreadyStored) {
                val txEntity = TransactionEntity(
                    bankCode = parsed.bankCode,
                    accountMask = parsed.accountMask,
                    type = parsed.transactionType.name,
                    amount = parsed.transactionAmount,
                    description = parsed.description,
                    timestamp = parsed.timestamp,
                    smsBody = parsed.description,
                    runningBalance = parsed.balance
                )
                transactionDao.insert(txEntity)
            }
        }
    }

    override suspend fun upsertAccount(account: BankAccount) {
        val existing = accountDao.findAccount(account.bankCode, account.accountMask)
        val entity = BankAccountEntity(
            id = existing?.id ?: account.id,
            bankCode = account.bankCode,
            accountMask = account.accountMask,
            balance = account.balance,
            lastUpdated = account.lastUpdated
        )
        accountDao.upsert(entity)
    }

    override suspend fun insertTransaction(transaction: BankTransaction) {
        val entity = TransactionEntity(
            bankCode = transaction.bankCode,
            accountMask = transaction.accountMask,
            type = transaction.type.name,
            amount = transaction.amount,
            description = transaction.description,
            timestamp = transaction.timestamp,
            smsBody = transaction.smsBody,
            runningBalance = transaction.runningBalance
        )
        transactionDao.insert(entity)
    }

    override suspend fun deleteAllData() {
        transactionDao.deleteAll()
        accountDao.deleteAll()
    }

    override suspend fun getTransactionCount(): Int = transactionDao.getCount()

    override suspend fun getAccountCount(): Int = accountDao.getCount()

    private fun BankAccountEntity.toDomain() = BankAccount(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        balance = balance,
        lastUpdated = lastUpdated
    )

    private fun TransactionEntity.toDomain() = BankTransaction(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        type = try { TransactionType.valueOf(type) } catch (e: Exception) { TransactionType.DEBIT },
        amount = amount,
        description = description,
        timestamp = timestamp,
        smsBody = smsBody,
        runningBalance = runningBalance
    )
}