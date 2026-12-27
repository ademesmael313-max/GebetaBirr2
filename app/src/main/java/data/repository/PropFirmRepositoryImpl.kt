package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.data.local.dao.PropFirmDao
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmCertificateEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmCertificate
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import com.gebetabirr.ethiopia.domain.model.PropFirmSummary
import com.gebetabirr.ethiopia.domain.util.PropFirmAnalytics
import com.gebetabirr.ethiopia.domain.util.PropFirmInsights
import com.gebetabirr.ethiopia.domain.repository.PropFirmRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PropFirmRepositoryImpl @Inject constructor(
    private val dao: PropFirmDao
) : PropFirmRepository {

    override fun observeAccounts(): Flow<List<PropFirmAccount>> =
        dao.observeAccounts().map { rows -> rows.map { it.toDomain() } }

    override fun observePayments(): Flow<List<PropFirmPayment>> =
        dao.observePayments().map { rows -> rows.map { it.toDomain() } }

    override fun observeEvents(): Flow<List<PropFirmEvent>> =
        dao.observeEvents().map { rows -> rows.map { it.toDomain() } }

    override fun observeCertificates(): Flow<List<PropFirmCertificate>> =
        dao.observeCertificates().map { rows -> rows.map { it.toDomain() } }

    override suspend fun addCertificate(certificate: PropFirmCertificate) {
        dao.insertCertificate(certificate.toEntity())
    }

    override suspend fun removeCertificate(id: Long) {
        dao.deleteCertificate(id)
    }

    override suspend fun clearCertificates() {
        dao.deleteAllCertificates()
    }

    override fun observeSummary(): Flow<PropFirmSummary> =
        combine(
            dao.observeAccounts(),
            dao.observePayments(),
            dao.observeEvents()
        ) { accounts, payments, events ->
            summarise(accounts, payments, events)
        }

    override fun observeInsights(): Flow<PropFirmInsights> =
        combine(dao.observeAccounts(), dao.observePayments()) { accounts, payments ->
            PropFirmAnalytics.insights(
                accounts = accounts.map { it.toDomain() },
                payments = payments.map { it.toDomain() }
            )
        }

    override suspend fun setPurchaseAmount(paymentId: Long, amountUsd: Double?) {
        // Only a receipt-qualified purchase can be edited here. An amount typed on its own cannot
        // promote a pending payout into a settled financial event.
        dao.setPaymentAmount(paymentId, amountUsd)
    }

    override suspend fun cleanupUnverifiedFinancialRecords(): Int =
        dao.cleanupUnverifiedFinancialRecords()

    override suspend fun clearAll() {
        dao.deleteAllAccounts()
        dao.deleteAllEvents()
        dao.deleteAllPayments()
    }

    private fun summarise(
        accounts: List<PropFirmAccountEntity>,
        payments: List<PropFirmPaymentEntity>,
        events: List<PropFirmEventEntity>
    ): PropFirmSummary {
        val purchases = payments.filter {
            (it.kind == PropFirmPaymentKind.PURCHASE.name ||
                it.kind == PropFirmPaymentKind.RESET.name) && it.isVerifiedFinancialRecord()
        }
        // Only evidence-qualified, settled payouts are income. Legacy and review-only rows remain
        // quarantined even if an older parser stored them as a purchase or payout.
        val payouts = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT.name && !it.amountUnconfirmed &&
                it.emailClassification == PropFirmEmailClassification.REAL_PAYOUT.name &&
                it.confidence >= PropFirmEmailClassification.MINIMUM_TOTAL_CONFIDENCE
        }
        val adEvents = events.filter { it.kind == PropFirmEventKind.AD.name }
        // A firm that only ever marketed: it will have no account row, which is correct, so the
        // dashboard names it explicitly rather than leaving the user wondering where it went.
        val firmsWithAccounts = accounts.map { it.firmCode }.toSet()
        val marketingOnly = adEvents.map { it.firmCode }.distinct()
            .filterNot { it in firmsWithAccounts }

        return PropFirmSummary(
            totalAccounts = accounts.size,
            boughtAccounts = purchases.size,
            breachedAccounts = accounts.count { it.status == PropFirmAccountStatus.BREACHED.name },
            passedAccounts = accounts.count { it.status == PropFirmAccountStatus.PASSED.name },
            activeAccounts = accounts.count { it.status == PropFirmAccountStatus.IN_PROGRESS.name },
            phase1Accounts = accounts.count {
                it.phase == PropFirmPhase.PHASE_1.name &&
                    it.status == PropFirmAccountStatus.IN_PROGRESS.name
            },
            phase2Accounts = accounts.count {
                it.phase == PropFirmPhase.PHASE_2.name &&
                    it.status == PropFirmAccountStatus.IN_PROGRESS.name
            },
            fundedAccounts = accounts.count { it.phase == PropFirmPhase.FUNDED.name },
            spentUsd = purchases.sumOf { it.amountUsd ?: 0.0 },
            payoutsUsd = payouts.sumOf { it.amountUsd ?: 0.0 },
            // Only purchases with no stated price count as "unknown"; a $0 known price does not.
            purchasesMissingAmount = purchases.count { it.amountUsd == null },
            adMails = adEvents.size,
            marketingOnlyFirms = marketingOnly
        )
    }
}

private fun PropFirmCertificateEntity.toDomain() = PropFirmCertificate(
    id = id,
    firmCode = firmCode,
    uri = uri,
    displayName = displayName,
    mimeType = mimeType,
    importedAt = importedAt
)

private fun PropFirmCertificate.toEntity() = PropFirmCertificateEntity(
    id = id,
    firmCode = firmCode,
    uri = uri,
    displayName = displayName,
    mimeType = mimeType,
    importedAt = importedAt
)

private fun PropFirmAccountEntity.toDomain() = PropFirmAccount(
    id = id,
    firmCode = firmCode,
    accountRef = accountRef,
    program = program,
    phase = enumOrDefault(phase, PropFirmPhase.UNKNOWN),
    status = enumOrDefault(status, PropFirmAccountStatus.IN_PROGRESS),
    breachRule = breachRule,
    sizeUsd = sizeUsd,
    openedAt = openedAt,
    lastEventAt = lastEventAt,
    emailCount = emailCount
)

private fun PropFirmPaymentEntity.isVerifiedFinancialRecord(): Boolean =
    confidence >= PropFirmEmailClassification.MINIMUM_TOTAL_CONFIDENCE && when (kind) {
        PropFirmPaymentKind.PURCHASE.name, PropFirmPaymentKind.RESET.name ->
            emailClassification == PropFirmEmailClassification.PURCHASE_OR_FEE.name
        PropFirmPaymentKind.PAYOUT.name ->
            emailClassification == PropFirmEmailClassification.REAL_PAYOUT.name
        else -> false
    }

private fun PropFirmPaymentEntity.toDomain() = PropFirmPayment(
    id = id,
    firmCode = firmCode,
    accountRef = accountRef,
    kind = enumOrDefault(kind, PropFirmPaymentKind.PURCHASE),
    amountUsd = amountUsd,
    occurredAt = occurredAt,
    description = description,
    sourceSubject = sourceSubject,
    sourceEmailKey = sourceEmailKey,
    amountUnconfirmed = amountUnconfirmed,
    amountSource = amountSource,
    emailClassification = enumOrDefault(
        emailClassification,
        PropFirmEmailClassification.UNKNOWN_REVIEW
    ),
    confidence = confidence,
    reasonTags = parseReasonTags(reasonTags)
)

private fun PropFirmEventEntity.toDomain() = PropFirmEvent(
    id = id,
    firmCode = firmCode,
    accountRef = accountRef,
    kind = enumOrDefault(kind, PropFirmEventKind.OTHER),
    occurredAt = occurredAt,
    subject = subject,
    sender = sender,
    phase = phase?.let { runCatching { PropFirmPhase.valueOf(it) }.getOrNull() },
    amountUsd = amountUsd,
    ruleName = ruleName,
    sourceEmailKey = sourceEmailKey,
    senderEmail = senderEmail,
    emailClassification = enumOrDefault(
        emailClassification,
        PropFirmEmailClassification.UNKNOWN_REVIEW
    ),
    confidence = confidence,
    reasonTags = parseReasonTags(reasonTags),
    requiresReview = requiresReview
)

private fun parseReasonTags(serialized: String): List<String> =
    serialized.split('|').map(String::trim).filter(String::isNotEmpty)

private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
    runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
