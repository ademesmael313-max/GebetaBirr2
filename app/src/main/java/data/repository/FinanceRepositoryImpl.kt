package com.gebetabirr.ethiopia.data.repository

import androidx.room.withTransaction
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CustomTransactionTagDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.CustomTransactionTagEntity
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.data.sms.EthiopianSmsParser
import com.gebetabirr.ethiopia.data.sms.SmsMessageIdentity
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionArrival
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.InternalTransferMatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val accountDao: BankAccountDao,
    private val transactionDao: TransactionDao,
    private val customTagDao: CustomTransactionTagDao,
    private val smsReviewDao: SmsReviewDao,
    private val smsParser: EthiopianSmsParser,
    private val arrivalQueue: TransactionArrivalQueue
) : FinanceRepository {

    /**
     * Account masks the parser positively identified as the user's own, and masks it identified
     * purely as a sender/receiver counterparty, accumulated while processing SMS. Used by
     * [repairAccounts] to fold counterparty-only rows (e.g. CBE receiver/sender numbers) out of
     * the account list.
     */
    private val ownMaskSeen = ConcurrentHashMap<String, MutableSet<String>>()
    private val counterpartyMaskSeen = ConcurrentHashMap<String, MutableSet<String>>()
    private val transactionInsertMutex = Mutex()
    private var latestSmsReviewUndo: SmsReviewUndoSnapshot? = null

    private sealed interface SmsReviewUndoSnapshot {
        val review: SmsReviewEntity

        data class Dismissed(override val review: SmsReviewEntity) : SmsReviewUndoSnapshot

        data class Imported(
            override val review: SmsReviewEntity,
            val previousTransaction: TransactionEntity?,
            val previousTransferPeers: List<TransactionEntity>,
            val insertedTransactionId: Long?,
            val accountId: Long?
        ) : SmsReviewUndoSnapshot
    }

    override fun getAllAccounts(): Flow<List<BankAccount>> =
        accountDao.getAllAccounts().map { rows ->
            oneAccountPerBank(rows).map { it.toDomain() }
        }

    override fun getAccountsByCategory(isWallet: Boolean): Flow<List<BankAccount>> =
        accountDao.getAllAccounts().map { rows ->
            oneAccountPerBank(rows)
                .filter { entity ->
                    val isW = BankRegistry.walletCodes.contains(entity.bankCode)
                    isW == isWallet
                }
                .map { it.toDomain() }
        }

    override fun getAccountById(id: Long): Flow<BankAccount?> =
        accountDao.getAccountById(id).map { it?.toDomain() }

    override fun getAccountsByBank(bankCode: String): Flow<List<BankAccount>> =
        accountDao.getAccountsByBank(bankCode).map { rows ->
            oneAccountPerBank(rows).map { it.toDomain() }
        }

    override fun getAllTransactions(): Flow<List<BankTransaction>> =
        transactionDao.getAllTransactions().map { list -> list.map { it.toDomain() } }

    override fun observeCustomTransactionTags(): Flow<List<CustomTransactionTag>> =
        customTagDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun createCustomTransactionTag(name: String): CustomTransactionTag? {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > TransactionCategoryIds.MAX_CUSTOM_NAME_LENGTH) {
            return null
        }
        return database.withTransaction {
            if (customTagDao.hasName(cleanName)) return@withTransaction null
            val entity = CustomTransactionTagEntity(
                id = TransactionCategoryIds.CUSTOM_PREFIX + UUID.randomUUID().toString(),
                name = cleanName
            )
            customTagDao.insert(entity)
            entity.toDomain()
        }
    }

    override suspend fun renameCustomTransactionTag(id: String, name: String): Boolean {
        val cleanName = name.trim()
        if (!id.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) || cleanName.isEmpty() ||
            cleanName.length > TransactionCategoryIds.MAX_CUSTOM_NAME_LENGTH
        ) return false
        return database.withTransaction {
            if (customTagDao.getById(id) == null || customTagDao.hasOtherName(cleanName, id)) {
                return@withTransaction false
            }
            customTagDao.rename(id, cleanName) > 0
        }
    }

    override suspend fun deleteCustomTransactionTag(id: String): Boolean = database.withTransaction {
        if (!id.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) || customTagDao.getById(id) == null) {
            return@withTransaction false
        }
        customTagDao.clearCategoryFromTransactions(id)
        customTagDao.deleteById(id) > 0
    }

    override fun getTransactionsByBank(bankCode: String): Flow<List<BankTransaction>> =
        transactionDao.getTransactionsByBank(bankCode).map { list -> list.map { it.toDomain() } }

    override fun getTransactionsByAccount(bankCode: String, accountMask: String): Flow<List<BankTransaction>> =
        transactionDao.getTransactionsByAccount(bankCode, accountMask).map { list -> list.map { it.toDomain() } }

    override fun getSmsReviewQueue(): Flow<List<SmsReviewItem>> =
        smsReviewDao.getAll().map { items -> items.map { it.toDomain() } }

    override suspend fun enqueueSmsForReview(
        sender: String,
        body: String,
        timestamp: Long,
        reason: String,
        suggestedType: TransactionType?,
        suggestedAmount: Double?
    ) {
        val bankCode = BankRegistry.findBySender(sender)?.code
        val duplicateWindow = SmsMessageIdentity.duplicateWindowMillis(body)
        if (body.isBlank() || BankRegistry.shouldIgnoreSmsSender(sender)) return

        transactionInsertMutex.withLock {
            if (smsReviewDao.hasDuplicate(
                    sender = sender,
                    bankCode = bankCode,
                    body = body,
                    timestamp = timestamp,
                    maxTimestampDifference = duplicateWindow
                )
            ) return@withLock
            val fingerprint = SmsMessageIdentity.fingerprint(bankCode ?: sender, body, timestamp)
            smsReviewDao.insert(
                SmsReviewEntity(
                    sender = sender,
                    body = body,
                    timestamp = timestamp,
                    suggestedBankCode = bankCode,
                    suggestedType = suggestedType?.name,
                    suggestedAmount = suggestedAmount,
                    reason = reason,
                    fingerprint = fingerprint
                )
            )
        }
    }

    override suspend fun importReviewedSms(
        reviewId: Long,
        bankCode: String,
        type: TransactionType,
        amount: Double,
        counterpartyName: String?,
        counterpartyMask: String?,
        categoryId: String?,
        note: String?
    ) {
        val undoSnapshot = transactionInsertMutex.withLock {
            val snapshot = database.withTransaction {
                val pending = smsReviewDao.getById(reviewId) ?: return@withTransaction null
                if (BankRegistry.shouldIgnoreSmsSender(pending.sender)) {
                    smsReviewDao.deleteById(reviewId)
                    return@withTransaction SmsReviewUndoSnapshot.Dismissed(pending)
                }
                val canonical = chooseCanonicalAccount(accountDao.getAccountsByBankOnce(bankCode))
                val description = pending.body.replace(Regex("\\s+"), " ").trim().take(80)
                val cleanedName = counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
                val cleanedMask = counterpartyMask?.trim()?.takeIf { it.isNotEmpty() }
                val accountHolderName = smsParser.extractAccountHolderName(pending.body)
                val existing = transactionDao.findBySmsMessage(
                    bankCode = pending.suggestedBankCode ?: bankCode,
                    smsBody = pending.body,
                    timestamp = pending.timestamp,
                    maxTimestampDifference = SmsMessageIdentity.duplicateWindowMillis(pending.body)
                )
                val resolvedCategoryId = normalizeCategoryId(categoryId ?: existing?.categoryId)
                val normalizedNote = normalizeNote(note ?: existing?.note)
                val previousTransferPeers = existing?.let { original ->
                    original.linkedTransferGroupId?.let { groupId ->
                        transactionDao.getTransactionsInTransferGroup(groupId)
                            .filterNot { it.id == original.id }
                    }
                }.orEmpty()
                val accountMask = canonical?.accountMask
                    ?: if (existing?.bankCode == bankCode) existing.accountMask else UNKNOWN_MASK

                val insertedTransactionId = if (existing != null) {
                    existing.linkedTransferGroupId?.let { transactionDao.unlinkTransferGroup(it) }
                    transactionDao.updateCorrection(
                        id = existing.id,
                        bankCode = bankCode,
                        accountMask = accountMask,
                        type = type.name,
                        amount = amount,
                        description = description,
                        counterpartyName = cleanedName,
                        counterpartyMask = cleanedMask,
                        accountHolderName = accountHolderName,
                        categoryId = resolvedCategoryId,
                        note = normalizedNote
                    )
                    null
                } else {
                    transactionDao.insert(
                        TransactionEntity(
                            bankCode = bankCode,
                            accountMask = accountMask,
                            type = type.name,
                            amount = amount,
                            description = description,
                            timestamp = pending.timestamp,
                            smsBody = pending.body,
                            runningBalance = null,
                            counterpartyName = cleanedName,
                            counterpartyMask = cleanedMask,
                            accountHolderName = accountHolderName,
                            categoryId = resolvedCategoryId,
                            note = normalizedNote
                        )
                    )
                }
                smsReviewDao.deleteById(reviewId)
                SmsReviewUndoSnapshot.Imported(
                    review = pending,
                    previousTransaction = existing,
                    previousTransferPeers = previousTransferPeers,
                    insertedTransactionId = insertedTransactionId,
                    accountId = canonical?.id
                )
            }
            if (snapshot != null) latestSmsReviewUndo = snapshot
            snapshot
        }

        val imported = undoSnapshot as? SmsReviewUndoSnapshot.Imported
        val insertedId = NewTransactionArrivalDetector.insertedTransactionId(
            existingRowsUpdated = if (imported?.previousTransaction != null) 1 else 0,
            generatedInsertId = imported?.insertedTransactionId ?: -1L
        )
        if (insertedId != null && imported != null) {
            arrivalQueue.offer(
                TransactionArrival(
                    transactionId = insertedId,
                    accountId = imported.accountId,
                    bankCode = bankCode,
                    type = type,
                    timestamp = imported.review.timestamp
                )
            )
        }
    }

    override suspend fun dismissReviewedSms(reviewId: Long) {
        transactionInsertMutex.withLock {
            val pending = smsReviewDao.getById(reviewId) ?: return@withLock
            smsReviewDao.deleteById(reviewId)
            latestSmsReviewUndo = SmsReviewUndoSnapshot.Dismissed(pending)
        }
    }

    override suspend fun undoLastSmsReviewAction(reviewId: Long) {
        transactionInsertMutex.withLock {
            val undo = latestSmsReviewUndo?.takeIf { it.review.id == reviewId } ?: return@withLock
            database.withTransaction {
                when (undo) {
                    is SmsReviewUndoSnapshot.Dismissed -> smsReviewDao.restore(undo.review)
                    is SmsReviewUndoSnapshot.Imported -> {
                        val previousTransaction = undo.previousTransaction
                        if (previousTransaction != null) {
                            transactionDao.insert(previousTransaction)
                            undo.previousTransferPeers.forEach { transactionDao.insert(it) }
                        } else {
                            undo.insertedTransactionId?.let { transactionDao.deleteById(it) }
                        }
                        smsReviewDao.restore(undo.review)
                    }
                }
            }
            latestSmsReviewUndo = null
        }
    }

    override suspend fun updateTransaction(transaction: BankTransaction) {
        database.withTransaction {
            val original = transactionDao.getById(transaction.id)
            val correctionAffectsTransferMatch = original != null && (
                original.bankCode != transaction.bankCode ||
                    original.type != transaction.type.name ||
                    original.amount != transaction.amount ||
                    original.description != transaction.description ||
                    original.counterpartyName != transaction.counterpartyName ||
                    original.counterpartyMask != transaction.counterpartyMask
                )
            if (correctionAffectsTransferMatch) {
                original?.linkedTransferGroupId?.let { transactionDao.unlinkTransferGroup(it) }
            }
            val resolvedCategoryId = normalizeCategoryId(transaction.categoryId)
            val normalizedNote = normalizeNote(transaction.note)
            val accountRows = accountDao.getAccountsByBankOnce(transaction.bankCode)
            val canonical = chooseCanonicalAccount(accountRows)
            val accountMask = canonical?.accountMask ?: if (original?.bankCode == transaction.bankCode) {
                original.accountMask
            } else {
                UNKNOWN_MASK
            }
            transactionDao.updateCorrection(
                id = transaction.id,
                bankCode = transaction.bankCode,
                accountMask = accountMask,
                type = transaction.type.name,
                amount = transaction.amount,
                description = transaction.description,
                counterpartyName = transaction.counterpartyName,
                counterpartyMask = transaction.counterpartyMask,
                accountHolderName = transaction.accountHolderName,
                categoryId = resolvedCategoryId,
                note = normalizedNote
            )
            smsReviewDao.deleteMatching(transaction.smsBody, transaction.timestamp)
        }
    }

    override suspend fun linkInternalTransferPair(
        debitTransactionId: Long,
        creditTransactionId: Long
    ): Boolean = database.withTransaction {
        val debitEntity = transactionDao.getById(debitTransactionId) ?: return@withTransaction false
        val creditEntity = transactionDao.getById(creditTransactionId) ?: return@withTransaction false
        val debit = debitEntity.toDomain()
        val credit = creditEntity.toDomain()
        if (InternalTransferMatcher.matchPair(debit, credit) == null) return@withTransaction false

        val groupId = UUID.randomUUID().toString()
        val updatedRows = transactionDao.assignTransferGroup(
            debitId = debitTransactionId,
            creditId = creditTransactionId,
            groupId = groupId
        )
        if (updatedRows == 2) {
            true
        } else {
            transactionDao.unlinkTransferGroup(groupId)
            false
        }
    }

    override suspend fun dismissInternalTransferSuggestion(
        debitTransactionId: Long,
        creditTransactionId: Long
    ): Boolean = database.withTransaction {
        val debitEntity = transactionDao.getById(debitTransactionId) ?: return@withTransaction false
        val creditEntity = transactionDao.getById(creditTransactionId) ?: return@withTransaction false
        if (InternalTransferMatcher.matchPair(debitEntity.toDomain(), creditEntity.toDomain()) == null) {
            return@withTransaction false
        }
        transactionDao.markPairNotInternal(debitTransactionId, creditTransactionId) == 2
    }

    override suspend fun unlinkInternalTransferPair(transactionId: Long): Boolean =
        database.withTransaction {
            val groupId = transactionDao.getById(transactionId)?.linkedTransferGroupId
                ?: return@withTransaction false
            transactionDao.unlinkTransferGroup(groupId) > 0
        }

    override suspend fun processParsedSms(parsed: ParsedSms) {
        processParsedSmsInternal(parsed)?.let { arrivalQueue.offer(it) }
    }

    override suspend fun processParsedSmsBatch(parsedMessages: List<ParsedSms>) {
        val arrivals = parsedMessages.mapNotNull { parsed -> processParsedSmsInternal(parsed) }
        arrivalQueue.offerBulk(arrivals)
    }

    private suspend fun processParsedSmsInternal(parsed: ParsedSms): TransactionArrival? {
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

        val account = resolveAccount(parsed.bankCode)
        val normalizedAccountMask = account?.let { normalizeMask(it.accountMask) }
        val accountIsCounterparty = normalizedAccountMask != null &&
            normalizedAccountMask in counterpartyMaskSeen[parsed.bankCode].orEmpty() &&
            normalizedAccountMask !in ownMaskSeen[parsed.bankCode].orEmpty()
        val effectiveMask = when {
            account == null -> requestedMask
            requestedMask == UNKNOWN_MASK -> account.accountMask
            account.accountMask == UNKNOWN_MASK -> requestedMask
            accountIsCounterparty -> requestedMask
            else -> account.accountMask
        }
        var resolvedAccountId = account?.id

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
        // stale message must never overwrite a fresher balance. Feedback records a roll
        // only for an accepted, actually changed balance; storage behavior stays unchanged.
        var balanceChange: Pair<Double, Double>? = null
        if (parsed.balance != null) {
            val isNewer = account == null || parsed.timestamp >= account.lastUpdated
            if (isNewer) {
                val previousBalance = account?.balance
                val persistedAccountId = accountDao.upsert(
                    BankAccountEntity(
                        id = account?.id ?: 0L,
                        bankCode = parsed.bankCode,
                        accountMask = effectiveMask,
                        balance = parsed.balance,
                        lastUpdated = parsed.timestamp
                    )
                )
                if (persistedAccountId > 0L) resolvedAccountId = persistedAccountId
                if (
                    previousBalance != null && previousBalance.isFinite() &&
                    parsed.balance.isFinite() && previousBalance != parsed.balance
                ) {
                    balanceChange = previousBalance to parsed.balance
                }
            }
        }

        if (
            parsed.reviewReason == null &&
            parsed.transactionType != null &&
            parsed.transactionAmount != null
        ) {
            // A rescan should enrich previously imported rows with the latest parser fields
            // (especially CBE counterparty data and the original SMS), not just skip duplicates.
            val smsBody = parsed.rawBody.ifBlank { parsed.description }
            val updatedRows = transactionDao.updateMatching(
                bankCode = parsed.bankCode,
                accountMask = effectiveMask,
                type = parsed.transactionType.name,
                amount = parsed.transactionAmount,
                timestamp = parsed.timestamp,
                smsBody = smsBody,
                maxTimestampDifference = SmsMessageIdentity.duplicateWindowMillis(smsBody),
                description = parsed.description,
                runningBalance = parsed.balance,
                counterpartyName = parsed.counterpartyName,
                counterpartyMask = parsedCounterpartyMask,
                accountHolderName = parsed.accountHolderName
            )
            var generatedInsertId = -1L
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
                    counterpartyMask = parsedCounterpartyMask,
                    accountHolderName = parsed.accountHolderName
                )
                generatedInsertId = insertTransactionIfNew(txEntity)
            }
            val newTransactionId = NewTransactionArrivalDetector.insertedTransactionId(
                existingRowsUpdated = updatedRows,
                generatedInsertId = generatedInsertId
            )
            if (newTransactionId != null) {
                return TransactionArrival(
                    transactionId = newTransactionId,
                    accountId = resolvedAccountId,
                    bankCode = parsed.bankCode,
                    type = parsed.transactionType,
                    timestamp = parsed.timestamp,
                    previousBalance = balanceChange?.first,
                    newBalance = balanceChange?.second
                )
            }
        }
        return null
    }

    /**
     * Maps the account number found in an SMS onto an account row.
     *
     * Many Ethiopian bank/wallet SMS do not contain an account number at all ("your telebirr
     * wallet was debited..."). Every such message used to be attributed to a synthetic
     * `****0000` account, and a "known" mask could not be linked to it either. That produced a
     * growing pile of phantom accounts per bank and inflated the totals.
     */
    private suspend fun resolveAccount(bankCode: String): BankAccountEntity? {
        // Telebirr messages can expose different phone/account numbers in their bodies. Those
        // values identify recipients or senders, not separate Telebirr wallets, so keep one row
        // for the Telebirr bank and attach every message to its newest account row.
        if (bankCode.equals(BankRegistry.TELEBIRR_CODE, ignoreCase = true)) {
            return resolveTelebirrAccount()
        }

        val siblings = accountDao.getAccountsByBankOnce(bankCode)
        if (siblings.isEmpty()) return null

        // This app intentionally keeps one account row per institution. If SMS mentions a
        // different own-account mask, attach it to the bank's canonical row instead of creating
        // another account. A known own mask outranks masks seen only as transfer counterparties.
        return chooseCanonicalAccount(
            siblings,
            ownMasks = ownMaskSeen[bankCode].orEmpty(),
            counterpartyMasks = counterpartyMaskSeen[bankCode].orEmpty()
        )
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

        // The dashboard is intentionally one account row per bank/wallet. Fold any remaining
        // distinct masks into one canonical row while retaining the newest balance and history.
        // Do not collapse transaction rows here: legacy collisions cannot be safely identified
        // without the message identity and must remain untouched.
        collapseAccountsPerBank()
    }

    private suspend fun collapseAccountsPerBank() {
        val accountRows = accountDao.getAllAccountsOnce()
        if (accountRows.isEmpty()) return

        val persistedCounterpartyMasks = transactionDao.getCounterpartyMasks()
            .groupBy { it.bankCode }
            .mapValues { (_, rows) ->
                rows.mapNotNull { row -> row.counterpartyMask?.let(::normalizeMask) }.toSet()
            }

        for ((bankCode, rows) in accountRows.groupBy { it.bankCode }) {
            if (rows.size < 2) continue
            val ownMasks = ownMaskSeen[bankCode].orEmpty()
            val counterpartyMasks = counterpartyMaskSeen[bankCode].orEmpty() +
                persistedCounterpartyMasks[bankCode].orEmpty()
            var canonical = chooseCanonicalAccount(rows, ownMasks, counterpartyMasks) ?: continue

            for (duplicate in rows.filter { it.id != canonical.id }.sortedByDescending { it.lastUpdated }) {
                if (duplicate.lastUpdated > canonical.lastUpdated) {
                    canonical = canonical.copy(
                        balance = duplicate.balance,
                        lastUpdated = duplicate.lastUpdated
                    )
                    accountDao.upsert(canonical)
                }
                if (duplicate.accountMask != canonical.accountMask) {
                    transactionDao.rewriteAccountMask(
                        bankCode,
                        duplicate.accountMask,
                        canonical.accountMask
                    )
                }
                accountDao.deleteById(duplicate.id)
            }
        }
    }

    private fun oneAccountPerBank(rows: List<BankAccountEntity>): List<BankAccountEntity> =
        rows.groupBy { it.bankCode }
            .values
            .mapNotNull { bankRows ->
                val bankCode = bankRows.first().bankCode
                chooseCanonicalAccount(
                    bankRows,
                    ownMasks = ownMaskSeen[bankCode].orEmpty(),
                    counterpartyMasks = counterpartyMaskSeen[bankCode].orEmpty()
                )
            }
            .sortedBy { it.bankCode }

    private fun chooseCanonicalAccount(
        rows: List<BankAccountEntity>,
        ownMasks: Set<String> = emptySet(),
        counterpartyMasks: Set<String> = emptySet()
    ): BankAccountEntity? {
        if (rows.isEmpty()) return null

        val normalizedOwnMasks = ownMasks.map(::normalizeMask).toSet()
        val normalizedCounterpartyMasks = counterpartyMasks.map(::normalizeMask).toSet() - normalizedOwnMasks
        val positivelyOwnedRows = rows.filter { normalizeMask(it.accountMask) in normalizedOwnMasks }
        val nonCounterpartyRows = rows.filter { normalizeMask(it.accountMask) !in normalizedCounterpartyMasks }
        val candidates = when {
            positivelyOwnedRows.isNotEmpty() -> positivelyOwnedRows
            nonCounterpartyRows.isNotEmpty() -> nonCounterpartyRows
            else -> rows
        }
        val realAccountRows = candidates.filter { normalizeMask(it.accountMask) != UNKNOWN_MASK }
        return (realAccountRows.ifEmpty { candidates })
            .sortedWith(compareByDescending<BankAccountEntity> { it.lastUpdated }.thenBy { it.id })
            .firstOrNull()
    }

    private fun normalizeMask(mask: String): String {
        val digits = mask.filter { it.isDigit() }
        return if (digits.length >= 4) "****${digits.takeLast(4)}" else UNKNOWN_MASK
    }


    override suspend fun upsertAccount(account: BankAccount) {
        val siblings = accountDao.getAccountsByBankOnce(account.bankCode)
        val existing = chooseCanonicalAccount(siblings)
        if (existing == null) {
            accountDao.upsert(
                BankAccountEntity(
                    id = account.id,
                    bankCode = account.bankCode,
                    accountMask = account.accountMask,
                    balance = account.balance,
                    lastUpdated = account.lastUpdated
                )
            )
            return
        }

        val incomingMask = normalizeMask(account.accountMask)
        val effectiveMask = if (
            normalizeMask(existing.accountMask) == UNKNOWN_MASK && incomingMask != UNKNOWN_MASK
        ) {
            incomingMask
        } else {
            existing.accountMask
        }
        if (existing.accountMask != effectiveMask) {
            transactionDao.rewriteAccountMask(account.bankCode, existing.accountMask, effectiveMask)
        }
        val useIncomingBalance = account.lastUpdated >= existing.lastUpdated
        accountDao.upsert(
            existing.copy(
                accountMask = effectiveMask,
                balance = if (useIncomingBalance) account.balance else existing.balance,
                lastUpdated = maxOf(existing.lastUpdated, account.lastUpdated)
            )
        )
        if (siblings.size > 1) collapseAccountsPerBank()
    }

    override suspend fun insertTransaction(transaction: BankTransaction) {
        val smsBody = transaction.smsBody.ifBlank { transaction.description }
        if (
            transactionDao.hasDuplicateSmsMessage(
                bankCode = transaction.bankCode,
                smsBody = smsBody,
                timestamp = transaction.timestamp,
                maxTimestampDifference = SmsMessageIdentity.duplicateWindowMillis(smsBody)
            )
        ) return

        var bankRows = accountDao.getAccountsByBankOnce(transaction.bankCode)
        if (bankRows.size > 1) {
            collapseAccountsPerBank()
            bankRows = accountDao.getAccountsByBankOnce(transaction.bankCode)
        }
        val bankAccount = chooseCanonicalAccount(bankRows)
        val transactionMask = normalizeMask(transaction.accountMask)
        val effectiveMask = when {
            bankAccount == null -> transaction.accountMask
            normalizeMask(bankAccount.accountMask) == UNKNOWN_MASK && transactionMask != UNKNOWN_MASK ->
                transactionMask
            else -> bankAccount.accountMask
        }
        if (bankAccount != null && bankAccount.accountMask != effectiveMask) {
            transactionDao.rewriteAccountMask(
                transaction.bankCode,
                bankAccount.accountMask,
                effectiveMask
            )
            accountDao.updateMask(bankAccount.id, effectiveMask)
        }
        val entity = TransactionEntity(
            bankCode = transaction.bankCode,
            accountMask = effectiveMask,
            type = transaction.type.name,
            amount = transaction.amount,
            description = transaction.description,
            timestamp = transaction.timestamp,
            smsBody = smsBody,
            runningBalance = transaction.runningBalance,
            counterpartyName = transaction.counterpartyName,
            counterpartyMask = transaction.counterpartyMask,
            accountHolderName = transaction.accountHolderName,
            linkedTransferGroupId = transaction.linkedTransferGroupId,
            isInternalTransfer = transaction.isInternalTransfer,
            categoryId = normalizeCategoryId(transaction.categoryId),
            note = normalizeNote(transaction.note)
        )
        insertTransactionIfNew(entity)
    }

    private suspend fun insertTransactionIfNew(entity: TransactionEntity): Long =
        transactionInsertMutex.withLock {
            val duplicate = transactionDao.hasDuplicateSmsMessage(
                bankCode = entity.bankCode,
                smsBody = entity.smsBody,
                timestamp = entity.timestamp,
                maxTimestampDifference = SmsMessageIdentity.duplicateWindowMillis(entity.smsBody)
            )
            if (duplicate) -1L else transactionDao.insert(entity)
        }

    override suspend fun deleteAllData() {
        transactionDao.deleteAll()
        customTagDao.deleteAll()
        accountDao.deleteAll()
        smsReviewDao.deleteAll()
    }

    override suspend fun getTransactionCount(): Int = transactionDao.getCount()

    override suspend fun getAccountCount(): Int =
        oneAccountPerBank(accountDao.getAllAccountsOnce()).size

    override suspend fun getAccountSnapshot(): List<BankAccount> =
        oneAccountPerBank(accountDao.getAllAccountsOnce()).map { it.toDomain() }

    private suspend fun normalizeCategoryId(categoryId: String?): String? {
        val candidate = categoryId?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return when {
            candidate == TransactionCategoryIds.UNCATEGORIZED -> null
            candidate in TransactionCategoryIds.defaultIds -> candidate
            candidate.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) &&
                customTagDao.getById(candidate) != null -> candidate
            else -> null
        }
    }

    private fun normalizeNote(note: String?): String? = note
        ?.trim()
        ?.take(TransactionCategoryIds.MAX_NOTE_LENGTH)
        ?.takeIf(String::isNotEmpty)

    private fun CustomTransactionTagEntity.toDomain() = CustomTransactionTag(
        id = id,
        name = name
    )

    private fun BankAccountEntity.toDomain() = BankAccount(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        balance = balance,
        lastUpdated = lastUpdated
    )

    private fun SmsReviewEntity.toDomain() = SmsReviewItem(
        id = id,
        sender = sender,
        body = body,
        timestamp = timestamp,
        suggestedBankCode = suggestedBankCode,
        suggestedType = suggestedType?.let {
            runCatching { TransactionType.valueOf(it) }.getOrNull()
        },
        suggestedAmount = suggestedAmount,
        reason = reason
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
        counterpartyMask = counterpartyMask,
        accountHolderName = accountHolderName ?: smsParser.extractAccountHolderName(smsBody.ifBlank { description }),
        linkedTransferGroupId = linkedTransferGroupId,
        isInternalTransfer = isInternalTransfer,
        categoryId = categoryId,
        note = note
    )
}
