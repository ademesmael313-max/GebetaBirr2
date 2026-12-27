package com.gebetabirr.ethiopia.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class BackupRestoreRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferences: UserPreferences
) {
    suspend fun exportEncryptedBackup(uri: Uri, password: CharArray) {
        preferences.ensurePortablePreferencesMigrated()
        val payload = withContext(Dispatchers.IO) {
            database.withTransaction {
                readRoomPayload().copy(
                    preferences = preferences.backupPreferencesSnapshot()
                )
            }
        }
        withContext(Dispatchers.IO) {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Could not open selected backup destination")
            output.use { stream -> BackupFileCodec.writeEncrypted(stream, payload, password) }
        }
    }

    suspend fun readAndValidateBackup(uri: Uri, password: CharArray): DecodedBackup =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open selected backup file")
            input.use { stream -> BackupFileCodec.readEncrypted(stream, password) }
        }

    /** All backed-up Room rows and portable preferences commit or roll back together. */
    suspend fun restore(backup: BackupPayload, mode: BackupRestoreMode) {
        preferences.ensurePortablePreferencesMigrated()
        withContext(Dispatchers.IO) {
            database.withTransaction {
                if (mode == BackupRestoreMode.REPLACE) {
                    replaceRoomRows(backup)
                } else {
                    mergeRoomRows(backup)
                }
                preferences.restoreBackupPreferences(
                    snapshot = backup.preferences,
                    replace = mode == BackupRestoreMode.REPLACE
                )
            }
        }
    }

    private suspend fun readRoomPayload(): BackupPayload = BackupPayload(
        bankAccounts = database.bankAccountDao().getAllAccountsOnce(),
        transactions = database.transactionDao().getAllTransactionsOnce(),
        customTags = database.customTransactionTagDao().getAll(),
        pendingReviews = database.smsReviewDao().getAllOnce(),
        cryptoBalances = database.cryptoBalanceDao().getAllOnce(),
        cryptoTransactions = database.cryptoTransactionDao().getAllOnce(),
        propFirmAccounts = database.propFirmDao().getAccounts(),
        propFirmEvents = database.propFirmDao().getEventsForRebuild(),
        propFirmPayments = database.propFirmDao().getPayments(),
        propFirmCertificates = database.propFirmDao().getCertificates()
    )

    private suspend fun replaceRoomRows(backup: BackupPayload) {
        database.bankAccountDao().deleteAll()
        database.transactionDao().deleteAll()
        database.customTransactionTagDao().deleteAll()
        database.smsReviewDao().deleteAll()
        database.cryptoBalanceDao().clearAll()
        database.cryptoTransactionDao().clearAll()
        database.propFirmDao().deleteAllCertificates()
        database.propFirmDao().deleteAllEvents()
        database.propFirmDao().deleteAllPayments()
        database.propFirmDao().deleteAllAccounts()

        backup.bankAccounts.forEachChunk { database.bankAccountDao().upsertAll(it) }
        backup.transactions.forEachChunk { database.transactionDao().insertAll(it) }
        backup.customTags.forEachChunk { database.customTransactionTagDao().upsertAll(it) }
        backup.pendingReviews.forEachChunk { database.smsReviewDao().restoreAll(it) }
        backup.cryptoBalances.forEachChunk { database.cryptoBalanceDao().upsertAll(it) }
        backup.cryptoTransactions.forEachChunk { database.cryptoTransactionDao().upsertAll(it) }
        backup.propFirmAccounts.forEachChunk { database.propFirmDao().insertAccounts(it) }
        backup.propFirmEvents.forEachChunk { database.propFirmDao().insertEvents(it) }
        backup.propFirmPayments.forEachChunk { database.propFirmDao().insertPayments(it) }
        backup.propFirmCertificates.forEachChunk { database.propFirmDao().insertCertificates(it) }
    }

    private suspend fun mergeRoomRows(backup: BackupPayload) {
        val local = readRoomPayload()
        val plan = BackupMergePlanner.plan(local, backup)
        plan.bankAccounts.forEachChunk { database.bankAccountDao().upsertAll(it) }
        plan.customTags.forEachChunk { database.customTransactionTagDao().upsertAll(it) }
        plan.transactions.forEachChunk { database.transactionDao().insertAll(it) }
        plan.pendingReviews.forEachChunk { database.smsReviewDao().restoreAll(it) }
        plan.cryptoBalances.forEachChunk { database.cryptoBalanceDao().upsertAll(it) }
        plan.cryptoTransactions.forEachChunk { database.cryptoTransactionDao().upsertAll(it) }
        plan.propFirmAccounts.forEachChunk { database.propFirmDao().insertAccounts(it) }
        plan.propFirmEvents.forEachChunk { database.propFirmDao().insertEvents(it) }
        plan.propFirmPayments.forEachChunk { database.propFirmDao().insertPayments(it) }
        plan.propFirmCertificates.forEachChunk { database.propFirmDao().insertCertificates(it) }
    }

    private suspend fun <T> List<T>.forEachChunk(
        action: suspend (List<T>) -> Unit
    ) {
        chunked(INSERT_CHUNK_SIZE).forEach { chunk -> action(chunk) }
    }

    private companion object {
        const val INSERT_CHUNK_SIZE = 500
    }
}
