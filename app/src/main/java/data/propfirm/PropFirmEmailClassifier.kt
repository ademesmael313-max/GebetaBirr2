package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.data.registry.PropFirmInfo
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentSource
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
    val program: String?,
    /**
     * Where [amountUsd] came from when the firm did not state it in the mail itself. "RECEIPT"
     * means the price was read out of the attached order-confirmation PDF. Null otherwise.
     */
    val amountSource: String? = null,
    /**
     * A payout amount the email states without confirming the transfer. Shown in the app as an
     * unconfirmed payout and excluded from income until the trader confirms what arrived.
     */
    val announcedPayoutUsd: Double? = null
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
    val occurredAt: Long,
    /**
     * Text read out of a PDF receipt attached to this mail. FundingPips puts the price only in
     * `receipt.pdf` and leaves the body silent, so without this the purchase has no amount.
     */
    val receiptText: String? = null,
    /**
     * The `X-Gmail-Labels` header of a Takeout message (e.g. `Inbox,Spam,Category Promotions`).
     * Mail the user's own mailbox already filed as spam is never treated as firm correspondence.
     */
    val gmailLabels: String = ""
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

        // Marketing is kept, not discarded: the dashboard shows the user exactly which mails were
        // excluded from the money numbers and why, instead of silently dropping them.
        if (isAdvertisement(firm, mail)) return advertisement(firm, mail)

        val subject = mail.subject.lowercase(Locale.ROOT)
        val body = mail.body.lowercase(Locale.ROOT)
        val haystack = "$subject\n$body"

        val accountRef = extractAccountRef(mail.subject, mail.body)
        val phase = extractPhase(haystack, subject)
        val accountSize = extractAccountSize(mail.subject)
        val program = extractProgram(mail.subject, mail.body)
        val ruleName = extractRuleName(mail.body)

        // A purchase receipt PDF is the authoritative price when the body does not state one.
        val receipt = if (mail.receiptText != null) {
            PropFirmReceiptParser.parse(mail.receiptText)
        } else {
            null
        }

        val bodyAmount = extractTransactionAmount(mail.subject, mail.body)

        val (kind, paymentKind) = classifyKind(subject, body, haystack, firm, bodyAmount)
        val announcedPayout = extractAnnouncedPayout(mail.subject, mail.body)
        // Alpha Trader / Alpha Funded correspondence is not reliable enough to use as a financial
        // record. Keep the classified mail for transparency, but never create a purchase, reset,
        // confirmed payout, or announced-payout row from either registered Alpha domain.
        val suppressAlphaPayment = firm.code == "ALPHA_TRADER" &&
            (paymentKind != null || announcedPayout != null)

        // Only money going out can be priced by a receipt. A payout mail never takes its figure
        // from an attachment: income has to be stated by the firm in the mail itself.
        val receiptAmount = receipt?.totalUsd?.takeIf { it > 0.0 }
        val amount = if (suppressAlphaPayment) {
            null
        } else if (paymentKind == PropFirmPaymentKind.PURCHASE ||
            paymentKind == PropFirmPaymentKind.RESET
        ) {
            bodyAmount ?: receiptAmount
        } else {
            bodyAmount
        }

        return ClassifiedPropFirmEmail(
            sourceEmailKey = mail.sourceEmailKey,
            firmCode = firm.code,
            kind = if (suppressAlphaPayment) PropFirmEventKind.OTHER else kind,
            paymentKind = if (suppressAlphaPayment) null else paymentKind,
            accountRef = accountRef,
            phase = phase,
            amountUsd = amount,
            ruleName = ruleName,
            accountSizeUsd = accountSize ?: receipt?.accountSizeUsd,
            occurredAt = mail.occurredAt,
            subject = mail.subject,
            sender = mail.senderName,
            program = program ?: receipt?.program,
            amountSource = if (!suppressAlphaPayment && bodyAmount == null && receiptAmount != null) {
                PropFirmPaymentSource.RECEIPT
            } else {
                null
            },
            announcedPayoutUsd = announcedPayout.takeUnless { suppressAlphaPayment }
        ).let { classified ->
            // A figure that belongs to an unconfirmed payout must not also sit on the event as
            // money moved. It lives only in announcedPayoutUsd until the user confirms it.
            if (classified.announcedPayoutUsd != null) {
                classified.copy(amountUsd = null)
            } else {
                classified
            }
        }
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
        // Payouts. A payout only counts when the firm says it actually paid this user.
        if (PAYOUT_HINTS.any { subject.contains(it) }) {
            return if (isPaidPayout(subject, body)) {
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
     * True when a mail from a registered firm is promotional rather than account correspondence.
     *
     * Three independent signals, in order of strength:
     * 1. the mailbox itself filed it as Spam or under Promotions;
     * 2. the subject carries no transactional marker at all (see [isTransactional]);
     * 3. the subject is an explicit pitch ("% off", "giveaway", "Top 5 Payouts of the Week").
     */
    fun isAdvertisement(firm: PropFirmInfo, mail: PropFirmMailInput): Boolean {
        if (isSpamTagged(mail.gmailLabels)) return true
        if (isPromotionsTagged(mail.gmailLabels)) return true
        if (PROMOTION_SUBJECT_ANYWHERE.any { mail.subject.lowercase(Locale.ROOT).contains(it) }) {
            return true
        }
        // "Top Payouts of the Week" passes the transactional word list because of "payout", but it
        // is proof-of-payout advertising, not money moved. This has to stay narrow: a transactional
        // approval-only notice can carry an announced amount, while advertising framing, firm-wide
        // totals and third-party stories belong in the excluded-mail view.
        val loweredSubject = mail.subject.lowercase(Locale.ROOT)
        val mentionsPayout = PAYOUT_HINTS.any { loweredSubject.contains(it) }
        if (mentionsPayout && !ACCOUNT_REF_SUBJECT.containsMatchIn(mail.subject) &&
            !isPaidPayout(mail.subject, mail.body)
        ) {
            // Deliberately excludes AGGREGATE_AMOUNT: "$3,244,807 Paid Out" is already caught by
            // the "paid out" marketing wording. An approval-only "$51,548 Payout Approved" stays
            // a transactional announcement, not marketing and not confirmed income.
            val advertising = MARKETING_PAYOUT_SUBJECT.any { loweredSubject.contains(it) } ||
                THIRD_PARTY_PAYOUT_SUBJECT.containsMatchIn(mail.subject)
            if (advertising) return true
        }
        return !isTransactional(firm, mail.subject)
    }

    /** Gmail's own Promotions category is marketing by definition. */
    fun isPromotionsTagged(gmailLabels: String): Boolean {
        if (gmailLabels.isBlank()) return false
        return gmailLabels.lowercase(Locale.ROOT).contains("category promotions")
    }

    private fun advertisement(firm: PropFirmInfo, mail: PropFirmMailInput) = ClassifiedPropFirmEmail(
        sourceEmailKey = mail.sourceEmailKey,
        firmCode = firm.code,
        kind = PropFirmEventKind.AD,
        paymentKind = null,
        accountRef = null,
        phase = null,
        amountUsd = null,
        ruleName = null,
        accountSizeUsd = null,
        occurredAt = mail.occurredAt,
        subject = mail.subject,
        sender = mail.senderName,
        program = null
    )

    /**
     * A payout figure the email states but does not confirm as transferred. Recorded so the mail
     * is not lost, excluded from [PropFirmSummary.payoutsUsd] until the user confirms the amount.
     */
    fun extractAnnouncedPayout(subject: String, body: String): Double? {
        if (!PAYOUT_HINTS.any { subject.lowercase(Locale.ROOT).contains(it) }) return null
        if (isPaidPayout(subject, body)) return null
        if (THIRD_PARTY_PAYOUT_SUBJECT.containsMatchIn(subject)) return null
        return extractTransactionAmount(subject, body)
    }

    /** True when the mailbox itself filed this message as spam. */
    fun isSpamTagged(gmailLabels: String): Boolean {
        if (gmailLabels.isBlank()) return false
        return gmailLabels.split(',', ';')
            .any { it.trim().equals("spam", ignoreCase = true) }
    }

    /**
     * Decides whether a payout subject/body contains evidence that the transfer was actually sent
     * or paid. An approval by itself is not proof of income.
     *
     * Firms send three things that mention a payout:
     *
     * 1. **Transfer evidence** - "Your $51,548 Payout Has Been Sent", "Your payout has been sent",
     *    or "Payout Completed". This can count as income for firms whose mail is eligible for
     *    financial records.
     * 2. **Marketing proof** - "Top 5 Payouts of the Week", "$3,244,807 Paid Out", "$3.3M+
     *    Rewarded Last Week", "One payout, huge impact", "This week's payout hall of fame",
     *    "The secret recipe for payouts". These advertise the firm using other people's results.
     * 3. **Someone else's payout** - "His first payout in 4 years", "Our first trader",
     *    "My Last Prop Firm Payout". Wrong person entirely.
     *
     * An approval-only subject such as "Payout Approved" remains an unconfirmed announcement (if
     * it states an amount), not a paid payout. A subject that merely says "unlock your payout",
     * "request a payout", "your payout is pending", or "your payout's missing" is also unpaid.
     *
     * A running total ("Your $482,490 In Payouts") is rejected as well: the individual receipts
     * behind that figure are already in the ledger, so counting the summary would double income.
     */
    fun isPaidPayout(subject: String, body: String): Boolean {
        val trimmed = subject.trim()

        // Third party named as the subject of the payout.
        if (THIRD_PARTY_PAYOUT_SUBJECT.containsMatchIn(trimmed)) return false

        // Aggregate figures advertised by the firm ("$3.3M+ Rewarded", "$3,000,000+ Paid Out").
        if (AGGREGATE_AMOUNT.containsMatchIn(trimmed)) return false

        // Marketing framing, e.g. "Top 5 Payouts of the Week", "payout hall of fame".
        if (MARKETING_PAYOUT_SUBJECT.any { lowered(trimmed).contains(it) }) return false

        // A running total ("Your $482,490 In Payouts") is a summary of receipts that are already
        // in the ledger individually. Counting it as well would double the income.
        if (CUMULATIVE_PAYOUT_SUBJECT.any { lowered(trimmed).contains(it) }) return false

        // Money owed but not yet paid: "pending", "request", "unlock", "missing", "next".
        if (UNPAID_PAYOUT_SUBJECT.any { lowered(trimmed).contains(it) }) return false

        return PAID_PAYOUT_SUBJECT.containsMatchIn(trimmed) ||
            PAID_PAYOUT_BODY.containsMatchIn(body)
    }

    private fun lowered(value: String) = value.lowercase(Locale.ROOT)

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
     * A bare "$51,548 Payout Approved" states an announced amount (not a confirmed transfer);
     * "$300,000 Account" is an account size, not money the user spent, so it is rejected here and
     * read by [extractAccountSize] instead.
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
            "unlock your account", "invoice paid", "your account", "challenge",
            "account password", "login details", "trading account", "account is live",
            " mission", "credentials are", "account number"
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
        // --- Payout recognition -------------------------------------------------------------
        // Approval alone is deliberately absent: it does not prove that the transfer was sent.
        // "$51,548 Payout Has Been Sent", "Your payout has been sent", "$482,490 In Payouts".
        val PAID_PAYOUT_SUBJECT = Regex(
            """(?:\$[\d,]|payout).{0,40}\b(?:paid|sent|processed|completed|is on its way|has been sent)\b""",
            RegexOption.IGNORE_CASE
        )
        // The body must likewise say the funds were sent/paid, not merely approved.
        val PAID_PAYOUT_BODY = Regex(
            """(?:payout|withdrawal)\s+(?:(?:of\s+)?\$?\s?[\d,]+\s+)?(?:has been|was|is)\s+(?:sent|processed|paid|completed)\b""" +
                """|(?:has been|successfully)\s+(?:approved|sent|processed)\s+(?:and\s+)?(?:sent|paid)\b""",
            RegexOption.IGNORE_CASE
        )
        // Someone else got the payout.
        val THIRD_PARTY_PAYOUT_SUBJECT = Regex(
            """(?i)\b(?:his|her|their|our\s+(?:first\s+)?trader|my\s+(?:last|first)\s+prop)""" +
                """|\btrader['\u2019]?s?\s+payout\b|\bwhat\s+\w+\s+did\s+with\s+(?:his|her|their)\b"""
        )
        // Firm-wide totals: "$3.3M+ Rewarded", "$3,000,000+ Paid Out", "$10M paid".
        val AGGREGATE_AMOUNT = Regex(
            """\$\s?[\d,.]+\s?[KMB]?\s*\+\s*(?:paid|rewarded|payout|given)""" +
                """|\b(?:M|K|B)\+\s*(?:paid|rewarded|payout)""",
            RegexOption.IGNORE_CASE
        )
        // Words that only appear in a pitch, never in account correspondence.
        val PROMOTION_SUBJECT_ANYWHERE = listOf(
            "% off", "off all", "off every", "flash sale", "last chance", "ends tonight",
            "buy one get one", "buy 4", "free proedge", "giveaway", "father's day", "eid mubarak",
            "cyber monday", "black friday", "pay day", "double the value", "bonus account",
            "claim ", "countdown", "cyber monday", "this pay day", "biggest giveaway",
            "standing between", "next big win", "omg ", "new flex sizes", "size matters",
            "remove your daily loss", "remove buffer", "what's your next"
        )
        // The firm talking about payouts in general.
        val MARKETING_PAYOUT_SUBJECT = listOf(
            "top 5 payout", "top payout", "top traders", "payout hall of fame", "payouts of the week",
            "payouts of the month", "of the week", "of the month", "this week", "this month",
            "hall of fame", "recipe", "huge impact", "your name could be next", "what happens after",
            "from doubt to payout", "monthly stats", "leading the", "why e8", "rewarded",
            "paid out", "payout certificates", "how to get paid", "first payout, on demand",
            "standing between you", "next big win", "what's your next"
        )
        // Lifetime / year-to-date totals rather than one transfer.
        val CUMULATIVE_PAYOUT_SUBJECT = listOf(
            "in payouts", "total payout", "total paid", "payouts to date", "lifetime",
            "so far", "to date", "this year", "all time", "monthly stats", "payout total"
        )
        // Asked for, promised, or hoped for - but not yet in the trader's pocket.
        val UNPAID_PAYOUT_SUBJECT = listOf(
            "pending", "request", "requested", "unlock", "missing", "awaiting", "await", "review",
            "next payout", "eligible", "withdrawal is", "expires", "up to", "could be", "is waiting",
            "on demand", "available", "claim", "process", "how to", "guide"
        )

        val PAYOUT_AMOUNT = Regex(
            """\$\s?([\d,]+(?:\.\d{1,2})?)(?![\d,])(?!\s*account)""",
            RegexOption.IGNORE_CASE
        )
        val PAYOUT_AMOUNT_BODY = Regex(
            """(?i)(?:payout|paid|amount)[^\n$]{0,40}\$\s?([\d,]+(?:\.\d{1,2})?)(?![\d,])(?!\s*account)"""
        )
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
