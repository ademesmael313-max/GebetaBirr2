package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmCertificateEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentSource
import kotlinx.coroutines.flow.Flow

@Dao
interface PropFirmDao {

    @Query("SELECT * FROM prop_firm_accounts ORDER BY status ASC, lastEventAt DESC")
    fun observeAccounts(): Flow<List<PropFirmAccountEntity>>

    @Query("SELECT * FROM prop_firm_events ORDER BY occurredAt DESC")
    fun observeEvents(): Flow<List<PropFirmEventEntity>>

    @Query("SELECT * FROM prop_firm_payments ORDER BY occurredAt DESC")
    fun observePayments(): Flow<List<PropFirmPaymentEntity>>

    @Query("SELECT * FROM prop_firm_certificates ORDER BY importedAt DESC")
    fun observeCertificates(): Flow<List<PropFirmCertificateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCertificate(certificate: PropFirmCertificateEntity): Long

    @Query("SELECT * FROM prop_firm_certificates ORDER BY importedAt DESC")
    suspend fun getCertificates(): List<PropFirmCertificateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCertificates(certificates: List<PropFirmCertificateEntity>)

    @Query("DELETE FROM prop_firm_certificates WHERE id = :id")
    suspend fun deleteCertificate(id: Long)

    @Query("DELETE FROM prop_firm_certificates")
    suspend fun deleteAllCertificates()

    @Query("SELECT * FROM prop_firm_accounts ORDER BY status ASC, lastEventAt DESC")
    suspend fun getAccounts(): List<PropFirmAccountEntity>

    /** Full event history used to rebuild the account projections after an import. */
    @Query("SELECT * FROM prop_firm_events ORDER BY occurredAt ASC")
    suspend fun getEventsForRebuild(): List<PropFirmEventEntity>

    @Query("SELECT * FROM prop_firm_payments ORDER BY occurredAt DESC")
    suspend fun getPayments(): List<PropFirmPaymentEntity>

    @Query("SELECT COUNT(*) FROM prop_firm_events")
    suspend fun getEventCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(accounts: List<PropFirmAccountEntity>)

    /**
     * Emails are deduplicated by their stable [PropFirmEventEntity.sourceEmailKey], so importing
     * an overlapping export twice never doubles a purchase or a payout.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<PropFirmEventEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PropFirmPaymentEntity>): List<Long>

    @Query("DELETE FROM prop_firm_events WHERE sourceEmailKey IN (:sourceEmailKeys)")
    suspend fun deleteEventsBySourceEmailKeys(sourceEmailKeys: List<String>)

    @Query("DELETE FROM prop_firm_payments WHERE sourceEmailKey IN (:sourceEmailKeys)")
    suspend fun deletePaymentsBySourceEmailKeys(sourceEmailKeys: List<String>)

    @Query("SELECT * FROM prop_firm_payments WHERE sourceEmailKey IN (:sourceEmailKeys)")
    suspend fun getPaymentsBySourceEmailKeys(sourceEmailKeys: List<String>): List<PropFirmPaymentEntity>

    /**
     * Replaces the stored classification for every message in a re-imported archive. Deleting
     * first is important: a message that no longer qualifies as a financial event must not leave
     * a stale legacy payment behind. Work is chunked below SQLite's bind-variable limit, while the
     * Room transaction keeps the entire replacement atomic.
     */
    @Transaction
    suspend fun replaceClassifiedSources(
        sourceEmailKeys: List<String>,
        events: List<PropFirmEventEntity>,
        payments: List<PropFirmPaymentEntity>
    ) {
        val uniqueKeys = sourceEmailKeys.distinct()
        if (uniqueKeys.isEmpty()) return

        val eventsBySource = events.groupBy { it.sourceEmailKey }
        val paymentsBySource = payments.groupBy { it.sourceEmailKey }
        for (sourceChunk in uniqueKeys.chunked(SOURCE_KEY_QUERY_CHUNK_SIZE)) {
            val previousPayments = getPaymentsBySourceEmailKeys(sourceChunk)
                .associateBy { it.sourceEmailKey }
            deleteEventsBySourceEmailKeys(sourceChunk)
            deletePaymentsBySourceEmailKeys(sourceChunk)

            val replacementEvents = sourceChunk.flatMap { eventsBySource[it].orEmpty() }
            val replacementPayments = sourceChunk.flatMap { sourceKey ->
                paymentsBySource[sourceKey].orEmpty().map { replacement ->
                    preserveManualPurchaseAmount(previousPayments[sourceKey], replacement)
                }
            }
            if (replacementEvents.isNotEmpty()) insertEvents(replacementEvents)
            if (replacementPayments.isNotEmpty()) insertPayments(replacementPayments)
        }
    }

    @Query(
        "SELECT sourceEmailKey FROM prop_firm_events WHERE " +
            "(kind = 'PURCHASE' AND (requiresReview = 1 OR " +
            "emailClassification != 'PURCHASE_OR_FEE' OR confidence < 0.95)) " +
            "OR (kind = 'PAYOUT' AND (requiresReview = 1 OR " +
            "emailClassification != 'REAL_PAYOUT' OR confidence < 0.95))"
    )
    suspend fun getUnverifiedFinancialEventKeys(): List<String>

    @Query(
        "SELECT sourceEmailKey FROM prop_firm_payments WHERE " +
            "((kind IN ('PURCHASE', 'RESET') AND " +
            "(emailClassification != 'PURCHASE_OR_FEE' OR confidence < 0.95)) OR " +
            "(kind = 'PAYOUT' AND emailClassification != 'PAYOUT_REQUESTED_OR_PENDING' AND " +
            "(emailClassification != 'REAL_PAYOUT' OR confidence < 0.95)))"
    )
    suspend fun getUnverifiedFinancialPaymentKeys(): List<String>

    /** Removes only the queried financial rows; lifecycle events sharing a source key are kept. */
    @Transaction
    suspend fun cleanupUnverifiedFinancialRecords(): Int {
        val eventKeys = getUnverifiedFinancialEventKeys().distinct()
        val paymentKeys = getUnverifiedFinancialPaymentKeys().distinct()
        if (eventKeys.isEmpty() && paymentKeys.isEmpty()) return 0
        for (chunk in eventKeys.chunked(SOURCE_KEY_QUERY_CHUNK_SIZE)) {
            deleteEventsBySourceEmailKeys(chunk)
        }
        for (chunk in paymentKeys.chunked(SOURCE_KEY_QUERY_CHUNK_SIZE)) {
            deletePaymentsBySourceEmailKeys(chunk)
        }
        return (eventKeys + paymentKeys).distinct().size
    }

    /** Lets the user fill a price only on a verified purchase row. */
    @Query(
        "UPDATE prop_firm_payments SET amountUsd = :amountUsd, amountSource = :source " +
            "WHERE id = :id AND kind IN ('PURCHASE', 'RESET') " +
            "AND emailClassification = 'PURCHASE_OR_FEE' AND confidence >= 0.95"
    )
    suspend fun setPaymentAmount(id: Long, amountUsd: Double?, source: String? = SOURCE_MANUAL)

    @Query("SELECT COUNT(*) FROM prop_firm_events WHERE kind = 'AD'")
    suspend fun getAdEventCount(): Int

    @Query("DELETE FROM prop_firm_accounts")
    suspend fun deleteAllAccounts()

    @Query("DELETE FROM prop_firm_events")
    suspend fun deleteAllEvents()

    @Query("DELETE FROM prop_firm_payments")
    suspend fun deleteAllPayments()

    companion object {
        const val SOURCE_KEY_QUERY_CHUNK_SIZE = 500

        /** The amount was typed in by the user, so no provenance note is shown. */
        const val SOURCE_MANUAL = PropFirmPaymentSource.MANUAL

        /** The amount was read out of a receipt PDF attached to the order-confirmation email. */
        const val SOURCE_RECEIPT = PropFirmPaymentSource.RECEIPT
    }
}

/** Re-importing a still-verified purchase must not erase a user-entered or user-cleared amount. */
internal fun preserveManualPurchaseAmount(
    previous: PropFirmPaymentEntity?,
    replacement: PropFirmPaymentEntity
): PropFirmPaymentEntity {
    if (previous == null || previous.sourceEmailKey != replacement.sourceEmailKey) return replacement
    val previousIsManualPurchase = previous.kind in setOf(
        PropFirmPaymentKind.PURCHASE.name,
        PropFirmPaymentKind.RESET.name
    ) && !previous.amountUnconfirmed && previous.amountSource == PropFirmDao.SOURCE_MANUAL
    val replacementIsVerifiedPurchase = replacement.kind in setOf(
        PropFirmPaymentKind.PURCHASE.name,
        PropFirmPaymentKind.RESET.name
    ) && replacement.emailClassification == PropFirmEmailClassification.PURCHASE_OR_FEE.name &&
        replacement.confidence >= PropFirmEmailClassification.MINIMUM_TOTAL_CONFIDENCE &&
        !replacement.amountUnconfirmed
    if (!previousIsManualPurchase || !replacementIsVerifiedPurchase) return replacement
    return replacement.copy(amountUsd = previous.amountUsd, amountSource = previous.amountSource)
}
