package com.gebetabirr.ethiopia.domain.repository

import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {

    fun getAllAccounts(): Flow<List<BankAccount>>

    fun getAccountsByCategory(isWallet: Boolean): Flow<List<BankAccount>>

    fun getAccountById(id: Long): Flow<BankAccount?>

    fun getAccountsByBank(bankCode: String): Flow<List<BankAccount>>

    fun getAllTransactions(): Flow<List<BankTransaction>>

    fun observeCustomTransactionTags(): Flow<List<CustomTransactionTag>>

    suspend fun createCustomTransactionTag(name: String): CustomTransactionTag?

    suspend fun renameCustomTransactionTag(id: String, name: String): Boolean

    /** Removes a custom tag and detaches its historical transactions as Uncategorized. */
    suspend fun deleteCustomTransactionTag(id: String): Boolean

    fun getTransactionsByBank(bankCode: String): Flow<List<BankTransaction>>

    fun getTransactionsByAccount(bankCode: String, accountMask: String): Flow<List<BankTransaction>>

    fun getSmsReviewQueue(): Flow<List<SmsReviewItem>>

    suspend fun enqueueSmsForReview(
        sender: String,
        body: String,
        timestamp: Long,
        reason: String,
        suggestedType: TransactionType? = null,
        suggestedAmount: Double? = null
    )

    suspend fun importReviewedSms(
        reviewId: Long,
        bankCode: String,
        type: TransactionType,
        amount: Double,
        counterpartyName: String?,
        counterpartyMask: String?,
        categoryId: String? = null,
        note: String? = null
    )

    suspend fun dismissReviewedSms(reviewId: Long)

    /** Reverses the most recent approval or dismissal for this review item while Undo is available. */
    suspend fun undoLastSmsReviewAction(reviewId: Long)

    suspend fun updateTransaction(transaction: BankTransaction)

    /** Persists a user-confirmed debit/credit pair using a shared local group ID. */
    suspend fun linkInternalTransferPair(debitTransactionId: Long, creditTransactionId: Long): Boolean

    /** Records the user's explicit "not a transfer" decision so heuristics do not override it. */
    suspend fun dismissInternalTransferSuggestion(debitTransactionId: Long, creditTransactionId: Long): Boolean

    /** Clears the shared group and restores both linked records to independent ledger items. */
    suspend fun unlinkInternalTransferPair(transactionId: Long): Boolean

    suspend fun processParsedSms(parsed: ParsedSms)

    /** Processes an inbox scan as one grouped arrival update instead of per-message feedback. */
    suspend fun processParsedSmsBatch(parsedMessages: List<ParsedSms>)

    /** Keeps one canonical account row per bank and re-points its transactions. */
    suspend fun repairAccounts()

    suspend fun upsertAccount(account: BankAccount)

    suspend fun insertTransaction(transaction: BankTransaction)

    suspend fun deleteAllData()

    suspend fun getTransactionCount(): Int

    suspend fun getAccountCount(): Int

    /** One-shot snapshot of the stored accounts (used by the SMS import). */
    suspend fun getAccountSnapshot(): List<BankAccount>
}
