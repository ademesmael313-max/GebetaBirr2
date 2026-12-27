package com.gebetabirr.ethiopia.domain.repository

import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmCertificate
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmSummary
import com.gebetabirr.ethiopia.domain.util.PropFirmInsights
import kotlinx.coroutines.flow.Flow

interface PropFirmRepository {
    fun observeAccounts(): Flow<List<PropFirmAccount>>
    fun observePayments(): Flow<List<PropFirmPayment>>
    fun observeEvents(): Flow<List<PropFirmEvent>>
    fun observeCertificates(): Flow<List<PropFirmCertificate>>
    fun observeSummary(): Flow<PropFirmSummary>

    /** Saves a user-selected document reference for a firm. */
    suspend fun addCertificate(certificate: PropFirmCertificate)

    /** Removes the document reference for the selected certificate. */
    suspend fun removeCertificate(id: Long)

    /** Removes all certificate references when the user clears all prop-firm data. */
    suspend fun clearCertificates()

    /** Breakeven, per-firm results and headline verdicts; one flow, derived from the same rows. */
    fun observeInsights(): Flow<PropFirmInsights>

    /** Fills in a price the firm's email did not state (pass null to clear it). */
    suspend fun setPurchaseAmount(paymentId: Long, amountUsd: Double?)

    /** Removes quarantined legacy financial rows that lack the evidence required by this parser. */
    suspend fun cleanupUnverifiedFinancialRecords(): Int

    suspend fun clearAll()
}
