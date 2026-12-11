package com.gebetabirr.ethiopia.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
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
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvents(events: List<PropFirmEventEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPayments(payments: List<PropFirmPaymentEntity>): List<Long>

    /** Lets the user fill in a price the firm's email did not state (e.g. a PDF-only receipt). */
    @Query(
        "UPDATE prop_firm_payments SET amountUsd = :amountUsd, amountSource = :source WHERE id = :id"
    )
    suspend fun setPaymentAmount(id: Long, amountUsd: Double?, source: String? = SOURCE_MANUAL)

    /**
     * Confirming an amount also clears [PropFirmPaymentEntity.amountUnconfirmed], which is what
     * lets an announced payout start counting towards income.
     */
    @Query(
        "UPDATE prop_firm_payments SET amountUsd = :amountUsd, amountUnconfirmed = 0, " +
            "amountSource = :source WHERE id = :id"
    )
    suspend fun confirmPaymentAmount(
        id: Long,
        amountUsd: Double?,
        source: String? = SOURCE_MANUAL
    )

    @Query("SELECT COUNT(*) FROM prop_firm_events WHERE kind = 'AD'")
    suspend fun getAdEventCount(): Int

    @Query("DELETE FROM prop_firm_accounts")
    suspend fun deleteAllAccounts()

    @Query("DELETE FROM prop_firm_events")
    suspend fun deleteAllEvents()

    @Query("DELETE FROM prop_firm_payments")
    suspend fun deleteAllPayments()

    companion object {
        /** The amount was typed in by the user, so no provenance note is shown. */
        const val SOURCE_MANUAL = PropFirmPaymentSource.MANUAL

        /** The amount was read out of a receipt PDF attached to the order-confirmation email. */
        const val SOURCE_RECEIPT = PropFirmPaymentSource.RECEIPT
    }
}
