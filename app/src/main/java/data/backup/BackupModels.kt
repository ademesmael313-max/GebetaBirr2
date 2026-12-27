package com.gebetabirr.ethiopia.data.backup

import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import com.gebetabirr.ethiopia.data.local.entity.CustomTransactionTagEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmCertificateEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity
import com.gebetabirr.ethiopia.data.sms.SmsMessageIdentity
import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Locale
import java.util.NavigableSet
import java.util.TreeSet

/** Only the portable, user-owned preferences are serialized into a backup. */
data class BackupPreferencesSnapshot(
    val overallBudgetEtb: String? = null,
    val providerBudgetsEtb: Map<String, String> = emptyMap(),
    val propFirmImportConsentGranted: Boolean = false,
    val propFirmLastImportAt: Long = 0L
)

data class BackupPayload(
    val bankAccounts: List<BankAccountEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val customTags: List<CustomTransactionTagEntity> = emptyList(),
    val pendingReviews: List<SmsReviewEntity> = emptyList(),
    val cryptoBalances: List<CryptoBalanceEntity> = emptyList(),
    val cryptoTransactions: List<CryptoTransactionEntity> = emptyList(),
    val propFirmAccounts: List<PropFirmAccountEntity> = emptyList(),
    val propFirmEvents: List<PropFirmEventEntity> = emptyList(),
    val propFirmPayments: List<PropFirmPaymentEntity> = emptyList(),
    val propFirmCertificates: List<PropFirmCertificateEntity> = emptyList(),
    val preferences: BackupPreferencesSnapshot = BackupPreferencesSnapshot()
)

data class DecodedBackup(
    val formatVersion: Int,
    val schemaVersion: Int,
    val payload: BackupPayload
)

data class BackupPreview(
    val schemaVersion: Int,
    val bankAccountCount: Int,
    val transactionCount: Int,
    val customTagCount: Int,
    val pendingReviewCount: Int,
    val cryptoBalanceCount: Int,
    val cryptoTransactionCount: Int,
    val propFirmAccountCount: Int,
    val propFirmEventCount: Int,
    val propFirmPaymentCount: Int,
    val propFirmCertificateCount: Int,
    val budgetTargetCount: Int,
    val propFirmImportConsentGranted: Boolean
) {
    companion object {
        fun from(backup: DecodedBackup): BackupPreview {
            val preferences = backup.payload.preferences
            return BackupPreview(
                schemaVersion = backup.schemaVersion,
                bankAccountCount = backup.payload.bankAccounts.size,
                transactionCount = backup.payload.transactions.size,
                customTagCount = backup.payload.customTags.size,
                pendingReviewCount = backup.payload.pendingReviews.size,
                cryptoBalanceCount = backup.payload.cryptoBalances.size,
                cryptoTransactionCount = backup.payload.cryptoTransactions.size,
                propFirmAccountCount = backup.payload.propFirmAccounts.size,
                propFirmEventCount = backup.payload.propFirmEvents.size,
                propFirmPaymentCount = backup.payload.propFirmPayments.size,
                propFirmCertificateCount = backup.payload.propFirmCertificates.size,
                budgetTargetCount = (if (preferences.overallBudgetEtb != null) 1 else 0) +
                    preferences.providerBudgetsEtb.size,
                propFirmImportConsentGranted = preferences.propFirmImportConsentGranted
            )
        }
    }
}

enum class BackupRestoreMode {
    MERGE,
    REPLACE
}

data class BackupMergePlan(
    val bankAccounts: List<BankAccountEntity>,
    val transactions: List<TransactionEntity>,
    val customTags: List<CustomTransactionTagEntity>,
    val pendingReviews: List<SmsReviewEntity>,
    val cryptoBalances: List<CryptoBalanceEntity>,
    val cryptoTransactions: List<CryptoTransactionEntity>,
    val propFirmAccounts: List<PropFirmAccountEntity>,
    val propFirmEvents: List<PropFirmEventEntity>,
    val propFirmPayments: List<PropFirmPaymentEntity>,
    val propFirmCertificates: List<PropFirmCertificateEntity>
)

/**
 * Plans idempotent merge inserts. Existing local rows win; newly imported auto-ID rows get ID 0 so
 * SQLite allocates a local primary key instead of replacing an unrelated row with the same ID.
 */
object BackupMergePlanner {
    fun plan(local: BackupPayload, incoming: BackupPayload): BackupMergePlan {
        val bankAccountKeys = local.bankAccounts
            .mapTo(mutableSetOf()) { it.bankCode to it.accountMask }
        val bankAccounts = incoming.bankAccounts
            .filter { bankAccountKeys.add(it.bankCode to it.accountMask) }
            .map { it.copy(id = 0L) }

        val tagMapping = mutableMapOf<String, String>()
        val localTagsById = local.customTags.associateBy { it.id }.toMutableMap()
        val localTagsByName = local.customTags
            .groupBy { normalizedTagName(it.name) }
            .mapValues { (_, tags) -> tags.first() }
            .toMutableMap()
        val tagsToInsert = mutableListOf<CustomTransactionTagEntity>()
        for (tag in incoming.customTags) {
            val sameId = localTagsById[tag.id]
            if (sameId != null && sameId.name.equals(tag.name, ignoreCase = true)) {
                tagMapping[tag.id] = sameId.id
                continue
            }

            val sameName = localTagsByName[normalizedTagName(tag.name)]
            if (sameName != null) {
                tagMapping[tag.id] = sameName.id
                continue
            }

            val chosenId = if (sameId == null) {
                tag.id
            } else {
                availableRemappedTagId(tag, localTagsById)
            }
            val restoredTag = tag.copy(id = chosenId)
            tagsToInsert += restoredTag
            localTagsById[chosenId] = restoredTag
            localTagsByName[normalizedTagName(restoredTag.name)] = restoredTag
            tagMapping[tag.id] = chosenId
        }

        val transactionTimes = mutableMapOf<Pair<String, String>, NavigableSet<Long>>()
        local.transactions.forEach { transaction ->
            transactionTimes
                .getOrPut(transaction.bankCode to transaction.smsBody) { TreeSet() }
                .add(transaction.timestamp)
        }
        val transactions = mutableListOf<TransactionEntity>()
        for (transaction in incoming.transactions) {
            val key = transaction.bankCode to transaction.smsBody
            val timestamps = transactionTimes.getOrPut(key) { TreeSet() }
            val duplicateWindow = SmsMessageIdentity.duplicateWindowMillis(transaction.smsBody)
            val lowerBound = if (transaction.timestamp < Long.MIN_VALUE + duplicateWindow) {
                Long.MIN_VALUE
            } else {
                transaction.timestamp - duplicateWindow
            }
            val upperBound = if (transaction.timestamp > Long.MAX_VALUE - duplicateWindow) {
                Long.MAX_VALUE
            } else {
                transaction.timestamp + duplicateWindow
            }
            val duplicate = timestamps.ceiling(lowerBound)?.let { it <= upperBound } == true
            if (duplicate) continue

            val mappedCategoryId = transaction.categoryId?.let(tagMapping::get) ?: transaction.categoryId
            transactions += transaction.copy(id = 0L, categoryId = mappedCategoryId)
            timestamps.add(transaction.timestamp)
        }

        val reviewFingerprints = local.pendingReviews.mapTo(mutableSetOf()) { it.fingerprint }
        val reviews = incoming.pendingReviews
            .filter { reviewFingerprints.add(it.fingerprint) }
            .map { it.copy(id = 0L) }

        val cryptoBalanceKeys = local.cryptoBalances
            .mapTo(mutableSetOf()) { it.exchangeCode to it.asset }
        val cryptoBalances = incoming.cryptoBalances
            .filter { cryptoBalanceKeys.add(it.exchangeCode to it.asset) }

        val cryptoTransactionKeys = local.cryptoTransactions
            .mapTo(mutableSetOf()) { it.exchangeCode to it.transactionId }
        val cryptoTransactions = incoming.cryptoTransactions
            .filter { cryptoTransactionKeys.add(it.exchangeCode to it.transactionId) }

        val propFirmAccountKeys = local.propFirmAccounts
            .mapTo(mutableSetOf()) { it.firmCode to it.accountKey }
        val propFirmAccounts = incoming.propFirmAccounts
            .filter { propFirmAccountKeys.add(it.firmCode to it.accountKey) }
            .map { it.copy(id = 0L) }

        val propFirmEventKeys = local.propFirmEvents.mapTo(mutableSetOf()) { it.sourceEmailKey }
        val propFirmEvents = incoming.propFirmEvents
            .filter { propFirmEventKeys.add(it.sourceEmailKey) }
            .map { it.copy(id = 0L) }

        val propFirmPaymentKeys = local.propFirmPayments.mapTo(mutableSetOf()) { it.sourceEmailKey }
        val propFirmPayments = incoming.propFirmPayments
            .filter { propFirmPaymentKeys.add(it.sourceEmailKey) }
            .map { it.copy(id = 0L) }

        val propFirmCertificateKeys = local.propFirmCertificates
            .mapTo(mutableSetOf()) { it.firmCode to it.uri }
        val propFirmCertificates = incoming.propFirmCertificates
            .filter { propFirmCertificateKeys.add(it.firmCode to it.uri) }
            .map { it.copy(id = 0L) }

        return BackupMergePlan(
            bankAccounts = bankAccounts,
            transactions = transactions,
            customTags = tagsToInsert,
            pendingReviews = reviews,
            cryptoBalances = cryptoBalances,
            cryptoTransactions = cryptoTransactions,
            propFirmAccounts = propFirmAccounts,
            propFirmEvents = propFirmEvents,
            propFirmPayments = propFirmPayments,
            propFirmCertificates = propFirmCertificates
        )
    }

    private fun normalizedTagName(name: String): String = name.trim().lowercase(Locale.ROOT)

    private fun availableRemappedTagId(
        tag: CustomTransactionTagEntity,
        existingById: Map<String, CustomTransactionTagEntity>
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${tag.id}\u0000${tag.name}".toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }
        val baseId = "backup:$digest"
        var candidate = baseId
        var suffix = 1
        while (existingById[candidate]?.name?.equals(tag.name, ignoreCase = true) == false) {
            candidate = "$baseId:$suffix"
            suffix++
        }
        return candidate
    }
}

internal fun String.isValidPositiveBudget(): Boolean = runCatching {
    val normalized = trim()
    val decimal = BigDecimal(normalized)
    val asDouble = normalized.toDouble()
    normalized.length <= 64 && decimal.compareTo(BigDecimal.ZERO) > 0 &&
        asDouble.isFinite() && asDouble > 0.0
}.getOrDefault(false)
