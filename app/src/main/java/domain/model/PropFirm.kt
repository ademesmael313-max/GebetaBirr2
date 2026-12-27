package com.gebetabirr.ethiopia.domain.model

/**
 * A proprietary-trading ("prop firm") account reconstructed from the firm's own emails.
 *
 * Everything here is derived on-device from emails the user explicitly imported. Nothing is
 * fetched, uploaded, or shared; a prop-firm account never becomes a bank account row.
 */
data class PropFirmAccount(
    val id: Long = 0L,
    val firmCode: String,
    /** The firm's own account reference, e.g. FundingPips `20137862`. Null when no ref was sent. */
    val accountRef: String?,
    /** Program label printed by the firm, e.g. "2 Step", "Practitioner", "ELITE". */
    val program: String?,
    val phase: PropFirmPhase,
    val status: PropFirmAccountStatus,
    /** Rule that ended the account, when the firm reported a breach. */
    val breachRule: String?,
    /** Last known account size in USD, when an email stated it (e.g. "$300,000 Account Is Ready"). */
    val sizeUsd: Double?,
    val openedAt: Long?,
    val lastEventAt: Long?,
    val emailCount: Int = 0
)

/** A money movement tied to a prop firm: money the trader paid, or money paid out to them. */
data class PropFirmPayment(
    val id: Long = 0L,
    val firmCode: String,
    val accountRef: String?,
    val kind: PropFirmPaymentKind,
    /**
     * Null when the firm's email does not state an amount. FundingPips, for example, sends
     * "Order confirmation" with the price only inside the attached PDF, so the amount has to be
     * entered by the user rather than guessed.
     */
    val amountUsd: Double?,
    val occurredAt: Long,
    val description: String,
    val sourceSubject: String,
    val sourceEmailKey: String,
    /**
     * True when the message describes a requested or pending payout, not a settled transfer.
     * These rows stay available for review and never count toward [PropFirmSummary.payoutsUsd].
     */
    val amountUnconfirmed: Boolean = false,
    /**
     * Provenance of [amountUsd] when it was not typed by the user, e.g. "RECEIPT" for a price
     * read out of the PDF attached to an order confirmation. Null for firm-stated or manual
     * amounts.
     */
    val amountSource: String? = null,
    val emailClassification: PropFirmEmailClassification = PropFirmEmailClassification.UNKNOWN_REVIEW,
    val confidence: Float = 0f,
    val reasonTags: List<String> = emptyList()
) {
    /** Strong, type-consistent email evidence exists, regardless of settlement state. */
    val isEvidenceVerifiedFinancialRecord: Boolean
        get() = confidence >= PropFirmEmailClassification.MINIMUM_TOTAL_CONFIDENCE && when (emailClassification) {
            PropFirmEmailClassification.REAL_PAYOUT -> kind == PropFirmPaymentKind.PAYOUT
            PropFirmEmailClassification.PURCHASE_OR_FEE ->
                kind == PropFirmPaymentKind.PURCHASE || kind == PropFirmPaymentKind.RESET
            else -> false
        }

    /** Legacy and review-only rows remain inspectable, but never contaminate money totals. */
    val countsTowardFinancialTotals: Boolean
        get() = isEvidenceVerifiedFinancialRecord && when (emailClassification) {
            PropFirmEmailClassification.REAL_PAYOUT -> !amountUnconfirmed
            PropFirmEmailClassification.PURCHASE_OR_FEE -> true
            else -> false
        }

    /** A pending payout is visible for context, but it is not a completed money movement. */
    val isPendingPayoutReview: Boolean
        get() = kind == PropFirmPaymentKind.PAYOUT &&
            emailClassification == PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING
}

/** One classified email, kept so the user can see (and correct) how it was read. */
data class PropFirmEvent(
    val id: Long = 0L,
    val firmCode: String,
    val accountRef: String?,
    val kind: PropFirmEventKind,
    val occurredAt: Long,
    val subject: String,
    val sender: String,
    val phase: PropFirmPhase?,
    val amountUsd: Double?,
    val ruleName: String?,
    val sourceEmailKey: String,
    val senderEmail: String = "",
    val emailClassification: PropFirmEmailClassification = PropFirmEmailClassification.UNKNOWN_REVIEW,
    val confidence: Float = 0f,
    val reasonTags: List<String> = emptyList(),
    val requiresReview: Boolean = true
) {
    val isVerifiedFinancialEvent: Boolean
        get() = !requiresReview &&
            confidence >= PropFirmEmailClassification.MINIMUM_TOTAL_CONFIDENCE && when (kind) {
            PropFirmEventKind.PURCHASE ->
                emailClassification == PropFirmEmailClassification.PURCHASE_OR_FEE
            PropFirmEventKind.PAYOUT ->
                emailClassification == PropFirmEmailClassification.REAL_PAYOUT
            else -> false
        }
}

/**
 * Where a payment's [PropFirmPayment.amountUsd] came from.
 *
 * A price read automatically out of an attached receipt PDF is still a machine reading, so the
 * app says so rather than presenting it as something the firm typed or the user entered.
 */
enum class PropFirmEmailClassification {
    REAL_PAYOUT,
    PAYOUT_REQUESTED_OR_PENDING,
    PURCHASE_OR_FEE,
    AD_PROMO,
    INFO_ONLY,
    UNKNOWN_REVIEW,
    ACCOUNT_LIFECYCLE;

    companion object {
        const val MINIMUM_TOTAL_CONFIDENCE = 0.95f
    }
}

object PropFirmPaymentSource {
    /** Typed in by the user on the payment row. */
    const val MANUAL = "MANUAL"

    /** Read out of the receipt PDF attached to the firm's order-confirmation email. */
    const val RECEIPT = "RECEIPT"
}

enum class PropFirmPaymentKind {
    /** Challenge / evaluation / instant-funding purchase. */
    PURCHASE,

    /** Paid reset after a breach, or an account upgrade. */
    RESET,

    /** Money the firm paid out to the trader. */
    PAYOUT
}

enum class PropFirmEventKind {
    PURCHASE,
    ACCOUNT_CREATED,
    PHASE_PASSED,
    PHASE_FAILED,
    BREACH,
    PAYOUT,

    /**
     * Promotional mail from a registered firm: sale blasts, "Top 5 Payouts of the Week" proof
     * campaigns, firm-wide totals. Kept so the user can see what was excluded and why, but never
     * counted as money and never allowed to create an account.
     */
    AD,
    OTHER
}

enum class PropFirmPhase {
    UNKNOWN,
    PHASE_1,
    PHASE_2,
    FUNDED
}

enum class PropFirmAccountStatus {
    /** Still being evaluated. */
    IN_PROGRESS,

    /** Failed a phase, or the firm reported a rule breach. */
    BREACHED,

    /** Passed every evaluation phase and is trading the firm's capital. */
    PASSED,

    /** The firm withdrew the program or the account expired without a breach (e.g. OANDA → FTMO). */
    CLOSED
}

/**
 * Headline numbers for the prop-firm tracker.
 *
 * [spentUsd] only counts payments whose amount is actually known, and [purchasesMissingAmount]
 * tells the UI how many bought accounts still have no amount, so the total is never overstated.
 */
data class PropFirmSummary(
    val totalAccounts: Int = 0,
    val boughtAccounts: Int = 0,
    val breachedAccounts: Int = 0,
    val passedAccounts: Int = 0,
    val activeAccounts: Int = 0,
    val phase1Accounts: Int = 0,
    val phase2Accounts: Int = 0,
    val fundedAccounts: Int = 0,
    val spentUsd: Double = 0.0,
    val payoutsUsd: Double = 0.0,
    val purchasesMissingAmount: Int = 0,
    /** Promotional mails seen from registered firms. Shown so the exclusion is auditable. */
    val adMails: Int = 0,
    /** Firms that sent marketing but never a single account email. */
    val marketingOnlyFirms: List<String> = emptyList()
) {
    val netUsd: Double get() = payoutsUsd - spentUsd
    val isProfit: Boolean get() = netUsd >= 0
}
