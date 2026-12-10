package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.data.registry.PropFirmInfo
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** A parsed but not yet persisted reading of one prop-firm email. */
data class ClassifiedPropFirmEmail(
    val sourceEmailKey: String,
    val firmCode: String,
    val kind: PropFirmEventKind,
    val paymentKind: PropFirmPaymentKind?,
    val accountRef: String?,
    val phase: PropFirmPhaseHint?,
    val amountUsd: Double?,
    val ruleName: String?,
    val accountSizeUsd: Double?,
    val occurredAt: Long,
    val subject: String,
    val sender: String,
    val program: String?
)

/**
 * A plain email handed to the classifier. Kept free of Android and Gmail types so the Takeout
 * importer can build it from a raw MIME message.
 */
data class PropFirmMailInput(
    val sourceEmailKey: String,
    val senderEmail: String,
    val senderName: String,
    val subject: String,
    val body: String,
    val occurredAt: Long
)

enum class PropFirmPhaseHint { PHASE_1, PHASE_2, FUNDED }

/**
 * Reads prop-firm account lifecycle out of transactional emails.
 *
 * The classifier is deliberately conservative: it only accepts mail from a registered firm
 * domain whose subject is transactional. Marketing mail from the same firms dwarfs the real
 * account mail (hundreds of sale blasts per receipt), so a permissive matcher would drown the
 * dashboard in noise. Amounts are only taken when the email states one; nothing is estimated.
 */
@Singleton
class PropFirmEmailClassifier @Inject constructor() {

    fun classify(mail: PropFirmMailInput): ClassifiedPropFirmEmail? {
        val firm = PropFirmRegistry.fromSenderEmail(mail.senderEmail) ?: return null
        if (!isTransactional(firm, mail.subject)) return null

        val subject = mail.subject.lowercase(Locale.ROOT)
        val body = mail.body.lowercase(Locale.ROOT)
        val haystack = "$subject\n$body"

        val accountRef = extractAccountRef(mail.subject, mail.body)
        val phase = extractPhase(haystack, subject)
        val amount = extractTransactionAmount(mail.subject, mail.body)
        val accountSize = extractAccountSize(mail.subject)
        val program = extractProgram(mail.subject, mail.body)
        val ruleName = extractRuleName(mail.body)

        val (kind, paymentKind) = classifyKind(subject, body, haystack, firm, amount)

        return ClassifiedPropFirmEmail(
            sourceEmailKey = mail.sourceEmailKey,
            firmCode = firm.code,
            kind = kind,
            paymentKind = paymentKind,
            accountRef = accountRef,
            phase = phase,
            amountUsd = amount,
            ruleName = ruleName,
            accountSizeUsd = accountSize,
            occurredAt = mail.occurredAt,
            subject = mail.subject,
            sender = mail.senderName,
            program = program
        )
    }

    fun isTransactional(firm: PropFirmInfo, subject: String): Boolean {
        val lowered = subject.lowercase(Locale.ROOT)
        if (firm.marketingSubjectFragments.any { lowered.contains(it) }) return false

        return TRANSACTIONAL_SUBJECT_HINTS.any { lowered.contains(it) } ||
            ACCOUNT_REF_SUBJECT.containsMatchIn(subject) ||
            // Credential mail often only names the account size, e.g.
            // "Important: Your $2,000,000 Account Password". That is transactional.
            SIZE_IN_SUBJECT.containsMatchIn(subject)
    }

    private fun classifyKind(
        subject: String,
        body: String,
        haystack: String,
        firm: PropFirmInfo,
        amount: Double?
    ): Pair<PropFirmEventKind, PropFirmPaymentKind?> {
        // Payouts. "approved" subjects carry the amount; pending notices do not.
        if (PAYOUT_HINTS.any { subject.contains(it) }) {
            val approved = APPROVED_HINTS.any { subject.contains(it) }
            return if (approved || amount != null) {
                PropFirmEventKind.PAYOUT to PropFirmPaymentKind.PAYOUT
            } else {
                PropFirmEventKind.OTHER to null
            }
        }

        // Rule breaches. Checked before "failed" so a breach is never lost as a generic failure.
        if (BREACH_HINTS.any { subject.contains(it) }) {
            return PropFirmEventKind.BREACH to null
        }

        if (PHASE_FAILED_HINTS.any { subject.contains(it) }) {
            return PropFirmEventKind.PHASE_FAILED to null
        }

        if (PHASE_PASSED_HINTS.any { subject.contains(it) }) {
            return PropFirmEventKind.PHASE_PASSED to null
        }

        if (PURCHASE_HINTS.any { subject.contains(it) }) {
            val isReset = RESET_HINTS.any { haystack.contains(it) }
            return PropFirmEventKind.PURCHASE to
                if (isReset) PropFirmPaymentKind.RESET else PropFirmPaymentKind.PURCHASE
        }

        if (ACCOUNT_CREATED_HINTS.any { subject.contains(it) }) {
            return PropFirmEventKind.ACCOUNT_CREATED to null
        }

        // Firms that only send a generic confirmation (Confirmo, Stripe-style invoices).
        if (firm.code == "FUNDINGPIPS" && GENERIC_PAYMENT_HINTS.any { subject.contains(it) }) {
            return PropFirmEventKind.PURCHASE to PropFirmPaymentKind.PURCHASE
        }

        return PropFirmEventKind.OTHER to null
    }

    /**
     * FundingPips prints the account reference in brackets in the subject (`[20137862]`).
     * Other firms use `account #1234567`, `Account 5551234`, or `#A1234567`.
     */
    fun extractAccountRef(subject: String, body: String): String? {
        BRACKET_REF.find(subject)?.groupValues?.getOrNull(1)?.let { return it }

        ACCOUNT_REF.find(subject)?.groupValues?.getOrNull(1)?.let { return it }
        ACCOUNT_REF.find(body)?.groupValues?.getOrNull(1)?.let { return it }

        return null
    }

    private fun extractPhase(haystack: String, subject: String): PropFirmPhaseHint? {
        // FundingPips names the stages Student/Practitioner rather than Phase 1/Phase 2.
        if (FUNDED_HINTS.any { subject.contains(it) }) return PropFirmPhaseHint.FUNDED
        if (subject.contains("practitioner") || subject.contains("phase 2") ||
            subject.contains("phase two") || subject.contains("verification")
        ) {
            return PropFirmPhaseHint.PHASE_2
        }
        if (subject.contains("student") || subject.contains("phase 1") ||
            subject.contains("phase one") || subject.contains("evaluation")
        ) {
            return PropFirmPhaseHint.PHASE_1
        }
        if (haystack.contains("funded account")) return PropFirmPhaseHint.FUNDED
        return null
    }

    /**
     * Only returns an amount when the email is unambiguous about it being the transaction value.
     * A bare "$51,548 Payout Approved" is clear; "$300,000 Account" is an account size, not money
     * the user spent, so it is rejected here and read by [extractAccountSize] instead.
     */
    fun extractTransactionAmount(subject: String, body: String): Double? {
        PAYOUT_AMOUNT.find(subject)?.groupValues?.getOrNull(1)?.let { return parseUsd(it) }

        if (subject.lowercase(Locale.ROOT).contains("payout")) {
            PAYOUT_AMOUNT_BODY.find(body)?.groupValues?.getOrNull(1)?.let { return parseUsd(it) }
        }

        PAID_AMOUNT.find(body)?.groupValues?.getOrNull(1)?.let { return parseUsd(it) }
        return null
    }

    /** Reads the account size advertised by credential emails, e.g. "$2,000,000 Account Password". */
    fun extractAccountSize(subject: String): Double? {
        SIZE_IN_SUBJECT.find(subject)?.groupValues?.getOrNull(1)?.let { return parseUsd(it) }
        return null
    }

    private fun extractProgram(subject: String, body: String): String? {
        PROGRAM_HINTS.firstOrNull { subject.lowercase(Locale.ROOT).contains(it.lowercase(Locale.ROOT)) }
            ?.let { return it }
        PROGRAM_HINTS.firstOrNull { body.lowercase(Locale.ROOT).contains(it.lowercase(Locale.ROOT)) }
            ?.let { return it }
        return null
    }

    private fun extractRuleName(body: String): String? {
        RULE_LINE.find(body)?.groupValues?.getOrNull(1)?.trim()?.let { rule ->
            return rule.trimEnd('.', '!', ',', ' ').takeIf { it.isNotEmpty() }
        }
        return RULE_KEYWORDS.firstOrNull { body.contains(it, ignoreCase = true) }
    }

    private fun parseUsd(raw: String): Double? =
        raw.replace(",", "").replace("$", "").toDoubleOrNull()

    private companion object {
        val TRANSACTIONAL_SUBJECT_HINTS = listOf(
            "order confirmation", "order confirmed", "payment receipt", "receipt",
            "account details", "account is ready", "credentials", "phase passed",
            "phase failed", "student phase", "practitioner", "trading rule",
            "rule breach", "breach", "payout", "withdrawal", "account created",
            "unlock your account", "invoice paid", "your account", "challenge"
        )

        val ACCOUNT_REF_SUBJECT = Regex("""\[\d{6,}\]""")

        val GENERIC_PAYMENT_HINTS = listOf(
            "invoice paid", "payment receipt", "thank you for your purchase", "order confirmation"
        )

        val PURCHASE_HINTS = listOf(
            "order confirmation", "order confirmed", "payment receipt", "invoice paid",
            "thank you for your purchase", "purchase"
        )
        val RESET_HINTS = listOf("reset", "retry", "re-enter", "upgrade")
        val PHASE_PASSED_HINTS = listOf(
            "phase passed", "phase 1 passed", "phase 2 passed", "student phase passed",
            "phase completed", "passed your phase", "successfully completed"
        )
        val PHASE_FAILED_HINTS = listOf("phase failed", "did not pass", "failed your phase")
        val BREACH_HINTS = listOf("rule breached", "breach", "violation")
        val PAYOUT_HINTS = listOf("payout", "withdrawal")
        val APPROVED_HINTS = listOf("approved", "sent", "processed", "paid", "completed")
        val ACCOUNT_CREATED_HINTS = listOf(
            "account details", "account is ready", "credentials are ready", "account created",
            "your account password", "login credentials", "account ready"
        )
        val FUNDED_HINTS = listOf(
            "funded account", "master account", "live account", "funded phase"
        )

        val BRACKET_REF = Regex("""\[(\d{5,})\]""")
        val ACCOUNT_REF = Regex(
            """(?i)account\s*(?:#|no\.?|number)?\s*([A-Z]?\d{5,})"""
        )

        // A dollar figure immediately followed by "account" is an account size, not money moved,
        // so it never counts as a transaction amount. The (?:[\d,]) guard stops the engine from
        // backtracking into the middle of a number just to satisfy the lookahead.
        val PAYOUT_AMOUNT = Regex(
            """\$\s?([\d,]+(?:\.\d{1,2})?)(?![\d,])(?!\s*account)""",
            RegexOption.IGNORE_CASE
        )
        val PAYOUT_AMOUNT_BODY = Regex("""(?i)(?:payout|paid|amount)[^\n$]{0,40}\$\s?([\d,]+(?:\.\d{1,2})?)""")
        val PAID_AMOUNT = Regex("""(?i)(?:amount paid|total|paid)\s*:?\s*\$\s?([\d,]+(?:\.\d{1,2})?)""")
        val SIZE_IN_SUBJECT = Regex("""\$([\d,]{4,})\s*account""", RegexOption.IGNORE_CASE)

        val PROGRAM_HINTS = listOf(
            "2 Step", "2-Step", "1 Step", "1-Step", "FLEX", "ELITE", "Practitioner",
            "Student", "Swing", "Instant Funding", "Aggressive", "Pro", "Rapid"
        )

        val RULE_LINE = Regex("""(?im)^\s*trading rule\s*:\s*(.+)$""")
        val RULE_KEYWORDS = listOf(
            "Maximum Daily Loss", "Maximum Total Loss", "Maximum Overall Loss",
            "Daily Drawdown", "Max Drawdown", "Profit Target", "Consistency Rule",
            "Minimum Trading Days", "News Trading", "Weekend Holding", "Hedging",
            "Martingale", "Copy Trading", "Scalping", "Gambling"
        )
    }
}
