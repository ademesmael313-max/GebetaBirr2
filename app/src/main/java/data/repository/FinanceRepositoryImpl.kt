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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceRepositoryImpl @Inject constructor(
    private val accountDao: BankAccountDao,
    private val transactionDao: TransactionDao
) : FinanceRepository {

    /**
     * Account masks the parser positively identified as the user's own, and masks it identified
     * purely as a sender/receiver counterparty, accumulated while processing SMS. Used by
     * [repairAccounts] to fold counterparty-only rows (e.g. CBE receiver/sender numbers) out of
     * the account list.
     */
    private val ownMaskSeen = ConcurrentHashMap<String, MutableSet<String>>()
    private val counterpartyMaskSeen = ConcurrentHashMap<String, MutableSet<String>>()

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
        val parsedOwnMask = normalizeMask(parsed.accountMask)
        val parsedCounterpartyMask = parsed.counterpartyMask
            ?.let { normalizeMask(it) }
            ?.takeIf { it != UNKNOWN_MASK }

        // Defense in depth: a sender/receiver account number from this very message must never
        // select an account row. If the parser's own-mask equals the counterparty mask, trust
        // neither and fall back to the bank's known account via the placeholder.
        val requestedMask = if (parsedCounterpartyMask != null && parsedCounterpartyMask == parsedOwnMask) {
            UNKNOWN_MASK
        } else {
            parsedOwnMask
        }

        if (requestedMask != UNKNOWN_MASK) {
            ownMaskSeen.computeIfAbsent(parsed.bankCode) { ConcurrentHashMap.newKeySet<String>() }
                .add(requestedMask)
        }
        if (parsedCounterpartyMask != null && parsedCounterpartyMask != requestedMask) {
            counterpartyMaskSeen.computeIfAbsent(parsed.bankCode) { ConcurrentHashMap.newKeySet<String>() }
                .add(parsedCounterpartyMask)
        }

        val account = resolveAccount(parsed.bankCode, requestedMask)
        val effectiveMask = when {
            account == null -> requestedMask
            requestedMask == UNKNOWN_MASK -> account.accountMask
            account.accountMask == UNKNOWN_MASK -> requestedMask
            else -> account.accountMask
        }

        // A placeholder row that has just been matched to a real account number is renamed
        // in place so the two never live side by side.
        if (account != null && account.accountMask != effectiveMask) {
            transactionDao.rewriteAccountMask(
                parsed.bankCode,
                account.accountMask,
                effectiveMask
            )
            accountDao.updateMask(account.id, effectiveMask)
        }

        // The balance shown for an account must come from the MOST RECENT SMS that
        // carries a balance. Scanning the inbox walks over older messages too, so a
        // stale message must never overwrite a fresher balance.
        if (parsed.balance != null) {
            val isNewer = account == null || parsed.timestamp >= account.lastUpdated
            if (isNewer) {
                accountDao.upsert(
                    BankAccountEntity(
                        id = account?.id ?: 0L,
                        bankCode = parsed.bankCode,
                        accountMask = effectiveMask,
                        balance = parsed.balance,
                        lastUpdated = parsed.timestamp
                    )
                )
            }
        }

        if (parsed.transactionType != null && parsed.transactionAmount != null) {
            // A rescan should enrich previously imported rows with the latest parser fields
            // (especially CBE counterparty data and the original SMS), not just skip duplicates.
            val smsBody = parsed.rawBody.ifBlank { parsed.description }
            val updatedRows = transactionDao.updateMatching(
                bankCode = parsed.bankCode,
                accountMask = effectiveMask,
                type = parsed.transactionType.name,
                amount = parsed.transactionAmount,
                timestamp = parsed.timestamp,
                description = parsed.description,
                smsBody = smsBody,
                runningBalance = parsed.balance,
                counterpartyName = parsed.counterpartyName,
                counterpartyMask = parsedCounterpartyMask
            )
            if (updatedRows == 0) {
                val txEntity = TransactionEntity(
                    bankCode = parsed.bankCode,
                    accountMask = effectiveMask,
                    type = parsed.transactionType.name,
                    amount = parsed.transactionAmount,
                    description = parsed.description,
                    timestamp = parsed.timestamp,
                    smsBody = smsBody,
                    runningBalance = parsed.balance,
                    counterpartyName = parsed.counterpartyName,
                    counterpartyMask = parsedCounterpartyMask
                )
                transactionDao.insert(txEntity)
            }
        }
    }

    /**
     * Maps the account number found in an SMS onto an account row.
     *
     * Many Ethiopian bank/wallet SMS do not contain an account number at all ("your telebirr
     * wallet was debited..."). Every such message used to be attributed to a synthetic
     * `****0000` account, and a "known" mask could not be linked to it either. That produced a
     * growing pile of phantom accounts per bank and inflated the totals.
     */
    private suspend fun resolveAccount(bankCode: String, mask: String): BankAccountEntity? {
        // Telebirr messages can expose different phone/account numbers in their bodies. Those
        // values identify recipients or senders, not separate Telebirr wallets, so keep one row
        // for the Telebirr bank and attach every message to its newest account row.
        if (bankCode.equals(BankRegistry.TELEBIRR_CODE, ignoreCase = true)) {
            return resolveTelebirrAccount()
        }

        accountDao.findAccount(bankCode, mask)?.let { return it }

        val siblings = accountDao.getAccountsByBankOnce(bankCode)
        if (siblings.isEmpty()) return null

        if (mask == UNKNOWN_MASK) {
            // Unknown account number: attach it to what we already know for this bank instead of
            // inventing an extra `****0000` account every time.
            return siblings.singleOrNull() ?: siblings.maxByOrNull { it.lastUpdated }
        }

        // A real account number showed up: adopt the placeholder row when it is all we know.
        val knownReal = siblings.filter { it.accountMask != UNKNOWN_MASK }
        if (knownReal.isEmpty()) return siblings.firstOrNull()

        return null
    }

    /** Keep a single Telebirr account, retaining the newest balance and moving its history. */
    private suspend fun resolveTelebirrAccount(): BankAccountEntity? {
        val telebirrAccounts = accountDao.getAccountsByBankOnce(BankRegistry.TELEBIRR_CODE)
        val canonical = telebirrAccounts.maxByOrNull { it.lastUpdated } ?: return null

        for (duplicate in telebirrAccounts) {
            if (duplicate.id == canonical.id) continue
            transactionDao.rewriteAccountMask(
                BankRegistry.TELEBIRR_CODE,
                duplicate.accountMask,
                canonical.accountMask
            )
            accountDao.deleteById(duplicate.id)
        }

        return canonical
    }

    override suspend fun repairAccounts() {
        val accounts = accountDao.getAllAccountsOnce()
        if (accounts.size < 2) return

        // 1. Rows that identify the same account collapse into the most recently updated one.
        for (rows in accounts.groupBy { it.bankCode to normalizeMask(it.accountMask) }.values) {
            if (rows.size < 2) continue
            val canonical = rows.maxByOrNull { it.lastUpdated } ?: continue
            for (row in rows) {
                if (row.id == canonical.id) continue
                transactionDao.rewriteAccountMask(row.bankCode, row.accountMask, canonical.accountMask)
                accountDao.deleteById(row.id)
            }
        }

        // 2. A `****0000` row is a stand-in for an account we could not identify — fold it into
        //    the bank's most recently updated real account so it cannot inflate the total.
        for (rows in accountDao.getAllAccountsOnce().groupBy { it.bankCode }.values) {
            val placeholders = rows.filter { it.accountMask == UNKNOWN_MASK }
            val real = rows.filter { it.accountMask != UNKNOWN_MASK }
            if (placeholders.isEmpty() || real.isEmpty()) continue

            val target = real.maxByOrNull { it.lastUpdated } ?: continue
            val newest = placeholders.maxByOrNull { it.lastUpdated }
            if (newest != null && newest.lastUpdated > target.lastUpdated) {
                accountDao.upsert(target.copy(balance = newest.balance, lastUpdated = newest.lastUpdated))
            }
            for (placeholder in placeholders) {
                transactionDao.rewriteAccountMask(
                    placeholder.bankCode,
                    placeholder.accountMask,
                    target.accountMask
                )
                accountDao.deleteById(placeholder.id)
            }
        }

        // 3. CBE-style notices list the sender's and receiver's account numbers. Rows created
        //    from such counterparty masks belong to the transaction, not to the account list:
        //    fold them into the bank's own account (tracked from messages where the parser
        //    positively identified ownership).
        for ((bankCode, cpMasks) in counterpartyMaskSeen) {
            val ownMasks = ownMaskSeen[bankCode].orEmpty()
            if (ownMasks.isEmpty()) continue

            val rows = accountDao.getAllAccountsOnce().filter { it.bankCode == bankCode }
            val ownRows = rows.filter { normalizeMask(it.accountMask) in ownMasks }
            if (ownRows.isEmpty()) continue

            var canonical = ownRows.maxByOrNull { it.lastUpdated } ?: continue
            val phantoms = rows.filter {
                val mask = normalizeMask(it.accountMask)
                mask in cpMasks && mask !in ownMasks && it.id != canonical.id
            }.sortedByDescending { it.lastUpdated }

            for (phantom in phantoms) {
                // The balance in a mis-attributed row is still the user's real balance; keep the
                // freshest one when moving it to the canonical account.
                if (phantom.lastUpdated > canonical.lastUpdated) {
                    canonical = canonical.copy(
                        balance = phantom.balance,
                        lastUpdated = phantom.lastUpdated
                    )
                    accountDao.upsert(canonical)
                }
                transactionDao.rewriteAccountMask(bankCode, phantom.accountMask, canonical.accountMask)
                accountDao.deleteById(phantom.id)
            }
        }

        // Telebirr is a single wallet even when legacy SMS-derived masks differ.
        resolveTelebirrAccount()

        // Folding accounts re-points transactions under one mask — collapse exact twins that
        // this re-attribution creates (same SMS parsed before and after the fold).
        transactionDao.dedupeTransactions()
    }

    private fun normalizeMask(mask: String): String {
        val digits = mask.filter { it.isDigit() }
        return if (digits.length >= 4) "****${digits.takeLast(4)}" else UNKNOWN_MASK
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
            runningBalance = transaction.runningBalance,
            counterpartyName = transaction.counterpartyName,
            counterpartyMask = transaction.counterpartyMask
        )
        transactionDao.insert(entity)
    }

    override suspend fun deleteAllData() {
        transactionDao.deleteAll()
        accountDao.deleteAll()
    }

    override suspend fun getTransactionCount(): Int = transactionDao.getCount()

    override suspend fun getAccountCount(): Int = accountDao.getCount()

    override suspend fun getAccountSnapshot(): List<BankAccount> =
        accountDao.getAllAccountsOnce().map { it.toDomain() }

    private fun BankAccountEntity.toDomain() = BankAccount(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        balance = balance,
        lastUpdated = lastUpdated
    )

    companion object {
        /** Mask used when an SMS does not contain an account/wallet number at all. */
        const val UNKNOWN_MASK = "****0000"
    }

    private fun TransactionEntity.toDomain() = BankTransaction(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        type = try { TransactionType.valueOf(type) } catch (e: Exception) { TransactionType.DEBIT },
        amount = amount,
        description = description,
        timestamp = timestamp,
        smsBody = smsBody,
        runningBalance = runningBalance,
        counterpartyName = counterpartyName,
        counterpartyMask = counterpartyMask
    )
}