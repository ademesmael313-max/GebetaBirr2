package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.data.registry.PropFirmInfo
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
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
    val amountSource: String? = null,
    val announcedPayoutUsd: Double? = null,
    val senderEmail: String = "",
    val emailClassification: PropFirmEmailClassification =
        PropFirmEmailClassification.UNKNOWN_REVIEW,
    val confidence: Float = 0f,
    val reasonTags: List<String> = emptyList(),
    val requiresReview: Boolean = true,
    /** In-memory diagnostic context only; raw message text is not persisted in Room. */
    val amountEvidenceExcerpt: String? = null,
    /** Presence (not values) of selected RFC 822 audit headers. */
    val auditHeadersPresent: List<String> = emptyList()
)

/** A plain email handed to the classifier, kept free of Android and Gmail types. */
data class PropFirmMailInput(
    val sourceEmailKey: String,
    val senderEmail: String,
    val senderName: String,
    val subject: String,
    val body: String,
    val occurredAt: Long,
    val receiptText: String? = null,
    val gmailLabels: String = "",
    /** Header names are normalized to lower-case by the Takeout reader. */
    val headers: Map<String, String> = emptyMap()
)

enum class PropFirmPhaseHint { PHASE_1, PHASE_2, FUNDED }

/**
 * Evidence-based classifier for emails from registered prop firms.
 *
 * Financial records require positive transaction proof. A mention of a challenge, payment,
 * purchase, payout, account size, or a dollar figure is never sufficient on its own.
 */
@Singleton
class PropFirmEmailClassifier @Inject constructor() {

    fun classify(mail: PropFirmMailInput): ClassifiedPropFirmEmail? {
        val firm = PropFirmRegistry.fromSenderEmail(mail.senderEmail) ?: return null
        val subjectText = EmailBodySanitizer.forSignals(mail.subject)
        val bodyText = EmailBodySanitizer.forAmountExtraction(mail.body)
        val marketingBodyText = EmailBodySanitizer.forMarketingSignals(mail.body)
        val receiptText = mail.receiptText.orEmpty()
        val searchable = "$subjectText\n$bodyText"
        val headerAuditTags = headerAuditTags(mail)
        val headerPromoTags = headerPromotionTags(mail)
        val copyTags = marketingCopyTags(firm, mail, subjectText, marketingBodyText)
        val promoTags = (headerPromoTags + copyTags).distinct()
        val hasHardPromoCopy = copyTags.any { it != "PROMO_NEWSLETTER_OR_FOOTER_COPY" }
        val hasExplicitPendingRequest = PERSONAL_PENDING_REQUEST.containsMatchIn(searchable)
        val allowPendingReview = isPersonalPendingPayout(searchable) &&
            !hasHardPromoCopy && (headerPromoTags.isEmpty() || hasExplicitPendingRequest)
        val announcedPayout = if (allowPendingReview) {
            extractAnnouncedPayout(subjectText, bodyText)
        } else {
            null
        }

        val payoutMatch = findSettledPayoutAmount(subjectText, bodyText)
        val payoutProofTags = payoutMatch?.let {
            structuralPayoutProofTags(subjectText, bodyText)
        }.orEmpty()
        val hasPromotionalSignals = promoTags.isNotEmpty()
        val hasPayoutReceiptTemplate = PAYOUT_RECEIPT_TEMPLATE.containsMatchIn("$subjectText\n$bodyText")
        val verifiedPayout = payoutMatch != null && payoutProofTags.isNotEmpty() &&
            (!hasPromotionalSignals || hasPayoutReceiptTemplate)

        val purchaseEvidence = purchaseEvidence(subjectText, bodyText, receiptText)
        val verifiedPurchase = purchaseEvidence.isVerified

        val accountRef = extractAccountRef(subjectText, bodyText)
        val phase = extractPhase(searchable.lowercase(Locale.ROOT), subjectText.lowercase(Locale.ROOT))
        val accountSize = extractAccountSize(subjectText)
        val program = extractProgram(subjectText, bodyText)
        val ruleName = extractRuleName(bodyText)
        val headerNames = AUDIT_HEADER_NAMES.filter { name ->
            mail.headers.keys.any { it.equals(name, ignoreCase = true) }
        }

        // Bulk or marketing signals are overridden only by an explicit payout receipt/statement
        // template, and only after the personal settlement, anchored amount and structural proof
        // checks above have all succeeded.
        if (verifiedPayout) {
            val settledPayout = payoutMatch ?: return null
            val reasons = buildList {
                add(settledPayout.ruleTag ?: "PERSONAL_SETTLEMENT_AMOUNT_PATTERN")
                add("PERSONAL_SETTLEMENT_AMOUNT_PATTERN")
                add("ANCHORED_AMOUNT_FOUND")
                addAll(payoutProofTags)
                if (hasPayoutReceiptTemplate && hasPromotionalSignals) {
                    add("VERIFIED_PAYOUT_RECEIPT_TEMPLATE_OVERRIDES_BULK_HEADER")
                }
                addAll(headerAuditTags)
                if (promoTags.isNotEmpty()) add("VERIFIED_TRANSACTION_OVERRIDES_MARKETING_SIGNAL")
            }.distinct()
            return ClassifiedPropFirmEmail(
                sourceEmailKey = mail.sourceEmailKey,
                firmCode = firm.code,
                kind = PropFirmEventKind.PAYOUT,
                paymentKind = PropFirmPaymentKind.PAYOUT,
                accountRef = accountRef,
                phase = phase,
                amountUsd = settledPayout.amount,
                ruleName = ruleName,
                accountSizeUsd = accountSize,
                occurredAt = mail.occurredAt,
                subject = mail.subject,
                sender = mail.senderName,
                program = program,
                senderEmail = mail.senderEmail,
                emailClassification = PropFirmEmailClassification.REAL_PAYOUT,
                confidence = 0.99f,
                reasonTags = reasons,
                requiresReview = false,
                amountEvidenceExcerpt = settledPayout.excerpt,
                auditHeadersPresent = headerNames
            )
        }

        if (verifiedPurchase) {
            val evidence = purchaseEvidence
            val chargedAmount = evidence.amount ?: return null
            val reasons = buildList {
                add("PURCHASE_RECEIPT_OR_INVOICE_INTENT")
                add("CHARGED_TOTAL_FOUND")
                add("ORDER_INVOICE_OR_TRANSACTION_ID_FOUND")
                add("PAYMENT_METHOD_FOUND")
                addAll(evidence.ruleTags)
                addAll(headerAuditTags)
                if (evidence.amountSource == PropFirmPaymentSource.RECEIPT) add("RECEIPT_PDF_TOTAL_USED")
                if (promoTags.isNotEmpty()) add("VERIFIED_TRANSACTION_OVERRIDES_MARKETING_SIGNAL")
            }.distinct()
            return ClassifiedPropFirmEmail(
                sourceEmailKey = mail.sourceEmailKey,
                firmCode = firm.code,
                kind = PropFirmEventKind.PURCHASE,
                paymentKind = evidence.paymentKind,
                accountRef = accountRef,
                phase = phase,
                amountUsd = chargedAmount.amount,
                ruleName = ruleName,
                accountSizeUsd = accountSize ?: PropFirmReceiptParser.parse(receiptText)?.accountSizeUsd,
                occurredAt = mail.occurredAt,
                subject = mail.subject,
                sender = mail.senderName,
                program = program ?: PropFirmReceiptParser.parse(receiptText)?.program,
                amountSource = evidence.amountSource,
                senderEmail = mail.senderEmail,
                emailClassification = PropFirmEmailClassification.PURCHASE_OR_FEE,
                confidence = 0.99f,
                reasonTags = reasons,
                requiresReview = false,
                amountEvidenceExcerpt = chargedAmount.excerpt,
                auditHeadersPresent = headerNames
            )
        }

        // Strong marketing or list signals win before any candidate dollar figure is offered to
        // the financial extractor. This includes generic payout claims and hypothetical balances.
        if (promoTags.isNotEmpty() && !allowPendingReview) {
            return advertisement(firm, mail, promoTags + headerAuditTags, headerNames)
        }

        if (announcedPayout != null) {
            val pendingMatch = findPendingPayoutAmount(subjectText, bodyText)
            return ClassifiedPropFirmEmail(
                sourceEmailKey = mail.sourceEmailKey,
                firmCode = firm.code,
                kind = PropFirmEventKind.OTHER,
                paymentKind = null,
                accountRef = accountRef,
                phase = phase,
                amountUsd = null,
                ruleName = ruleName,
                accountSizeUsd = accountSize,
                occurredAt = mail.occurredAt,
                subject = mail.subject,
                sender = mail.senderName,
                program = program,
                announcedPayoutUsd = announcedPayout,
                senderEmail = mail.senderEmail,
                emailClassification = PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING,
                confidence = 0.90f,
                reasonTags = buildList {
                    addAll(headerAuditTags)
                    addAll(promoTags)
                    add("PERSONAL_PENDING_PAYOUT_AMOUNT_PATTERN")
                    if (promoTags.isNotEmpty()) add("PERSONAL_PENDING_REQUEST_RETAINED_FOR_REVIEW")
                }.distinct(),
                requiresReview = true,
                amountEvidenceExcerpt = pendingMatch?.excerpt,
                auditHeadersPresent = headerNames
            )
        }

        val pendingPayout = allowPendingReview
        val financialIntent = hasFinancialIntent(searchable)
        if (pendingPayout || financialIntent) {
            val candidate = findReviewCandidateAmount(subjectText, bodyText)
            return ClassifiedPropFirmEmail(
                sourceEmailKey = mail.sourceEmailKey,
                firmCode = firm.code,
                kind = PropFirmEventKind.OTHER,
                paymentKind = null,
                accountRef = accountRef,
                phase = phase,
                amountUsd = candidate?.amount,
                ruleName = ruleName,
                accountSizeUsd = accountSize,
                occurredAt = mail.occurredAt,
                subject = mail.subject,
                sender = mail.senderName,
                program = program,
                senderEmail = mail.senderEmail,
                emailClassification = if (pendingPayout) {
                    PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING
                } else {
                    PropFirmEmailClassification.UNKNOWN_REVIEW
                },
                confidence = if (pendingPayout) 0.72f else 0.25f,
                reasonTags = buildList {
                    addAll(headerAuditTags)
                    if (pendingPayout) {
                        addAll(promoTags)
                        add("PENDING_PAYOUT_WITHOUT_ANCHORED_AMOUNT")
                        if (promoTags.isNotEmpty()) add("PERSONAL_PENDING_REQUEST_RETAINED_FOR_REVIEW")
                    } else {
                        add("FINANCIAL_INTENT_WITHOUT_REQUIRED_TRANSACTION_PROOF")
                    }
                }.distinct(),
                requiresReview = true,
                amountEvidenceExcerpt = candidate?.excerpt,
                auditHeadersPresent = headerNames
            )
        }

        val lifecycleKind = classifyLifecycleKind(subjectText, bodyText)
        if (lifecycleKind != PropFirmEventKind.OTHER || isInformationalMail(subjectText, bodyText, mail)) {
            val classification = if (lifecycleKind == PropFirmEventKind.OTHER) {
                PropFirmEmailClassification.INFO_ONLY
            } else {
                PropFirmEmailClassification.ACCOUNT_LIFECYCLE
            }
            return ClassifiedPropFirmEmail(
                sourceEmailKey = mail.sourceEmailKey,
                firmCode = firm.code,
                kind = lifecycleKind,
                paymentKind = null,
                accountRef = accountRef,
                phase = phase,
                amountUsd = null,
                ruleName = ruleName,
                accountSizeUsd = accountSize,
                occurredAt = mail.occurredAt,
                subject = mail.subject,
                sender = mail.senderName,
                program = program,
                senderEmail = mail.senderEmail,
                emailClassification = classification,
                confidence = 0.95f,
                reasonTags = (headerAuditTags + if (classification == PropFirmEmailClassification.INFO_ONLY) {
                    "INFORMATIONAL_MAIL_NO_FINANCIAL_TRANSACTION"
                } else {
                    "ACCOUNT_LIFECYCLE_EVENT"
                }).distinct(),
                requiresReview = false,
                auditHeadersPresent = headerNames
            )
        }

        return null
    }

    /** True only when a personal amount-anchored settlement also carries structural proof. */
    fun isPaidPayout(subject: String, body: String): Boolean {
        val cleanSubject = EmailBodySanitizer.forSignals(subject)
        val cleanBody = EmailBodySanitizer.forAmountExtraction(body)
        val marketingBody = EmailBodySanitizer.forMarketingSignals(body)
        val combined = "$cleanSubject\n$marketingBody"
        val promotional = listOf(
            PROMO_COPY,
            HYPOTHETICAL_AMOUNT,
            PAYOUT_FEATURE_HYPE,
            AGGREGATE_PAYOUT_RESULTS,
            NEWSLETTER_COPY,
            THIRD_PARTY_PAYOUT_STORY,
            FIRST_PERSON_PAYOUT_STORY
        ).any { it.containsMatchIn(combined) }
        return findSettledPayoutAmount(cleanSubject, cleanBody) != null &&
            structuralPayoutProofTags(cleanSubject, cleanBody).isNotEmpty() &&
            (!promotional || PAYOUT_RECEIPT_TEMPLATE.containsMatchIn(combined))
    }

    /** Compatibility helper; transaction values are read only from anchored receipt/settlement labels. */
    fun extractTransactionAmount(subject: String, body: String): Double? {
        val payout = findSettledPayoutAmount(
            EmailBodySanitizer.forSignals(subject),
            EmailBodySanitizer.forAmountExtraction(body)
        )
        if (payout != null) return payout.amount
        return findChargedTotal(EmailBodySanitizer.forAmountExtraction(body))?.amount
            ?: findChargedTotal(EmailBodySanitizer.forAmountExtraction(subject))?.amount
    }

    /** True when a mail is promotional after accounting for any verified transaction proof. */
    fun isAdvertisement(firm: PropFirmInfo, mail: PropFirmMailInput): Boolean {
        val subject = EmailBodySanitizer.forSignals(mail.subject)
        val body = EmailBodySanitizer.forAmountExtraction(mail.body)
        val marketingBody = EmailBodySanitizer.forMarketingSignals(mail.body)
        val promoTags = headerPromotionTags(mail) +
            marketingCopyTags(firm, mail, subject, marketingBody)
        val payoutIsVerified = findSettledPayoutAmount(subject, body) != null &&
            structuralPayoutProofTags(subject, body).isNotEmpty() &&
            (promoTags.isEmpty() || PAYOUT_RECEIPT_TEMPLATE.containsMatchIn("$subject\n$body"))
        if (payoutIsVerified) return false
        if (purchaseEvidence(subject, body, mail.receiptText.orEmpty()).isVerified) return false
        return promoTags.isNotEmpty()
    }

    fun isTransactional(firm: PropFirmInfo, subject: String): Boolean {
        val normalized = EmailBodySanitizer.forSignals(subject)
        return PURCHASE_INTENT.containsMatchIn(normalized) ||
            PAYOUT_CONTEXT.containsMatchIn(normalized.lowercase(Locale.ROOT)) ||
            classifyLifecycleKind(normalized, "") != PropFirmEventKind.OTHER ||
            ACCOUNT_REF_SUBJECT.containsMatchIn(normalized)
    }

    fun isSpamTagged(gmailLabels: String): Boolean =
        gmailLabels.split(',', ';').any { it.trim().equals("spam", ignoreCase = true) }

    fun isPromotionsTagged(gmailLabels: String): Boolean =
        gmailLabels.contains("category promotions", ignoreCase = true)

    fun extractAnnouncedPayout(subject: String, body: String): Double? {
        val cleanSubject = EmailBodySanitizer.forSignals(subject)
        val cleanBody = EmailBodySanitizer.forAmountExtraction(body)
        if (!isPersonalPendingPayout("$cleanSubject\n$cleanBody")) return null
        if (findSettledPayoutAmount(cleanSubject, cleanBody) != null) return null
        return findPendingPayoutAmount(cleanSubject, cleanBody)?.amount
    }

    fun extractAccountRef(subject: String, body: String): String? {
        BRACKET_REF.find(subject)?.groupValues?.getOrNull(1)?.let { return it }
        ACCOUNT_REF.find(subject)?.groupValues?.getOrNull(1)?.let { return it }
        ACCOUNT_REF.find(body)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun extractAccountSize(subject: String): Double? =
        SIZE_IN_SUBJECT.find(subject)?.groupValues?.getOrNull(1)?.let(::parseUsd)

    private fun advertisement(
        firm: PropFirmInfo,
        mail: PropFirmMailInput,
        reasons: List<String>,
        headerNames: List<String>
    ) = ClassifiedPropFirmEmail(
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
        program = null,
        senderEmail = mail.senderEmail,
        emailClassification = PropFirmEmailClassification.AD_PROMO,
        confidence = 1f,
        reasonTags = reasons.distinct(),
        requiresReview = false,
        auditHeadersPresent = headerNames
    )

    private fun headerAuditTags(mail: PropFirmMailInput): List<String> = buildList {
        val headers = mail.headers.keys.map { it.lowercase(Locale.ROOT) }.toSet()
        if ("list-unsubscribe" in headers) add("HEADER_LIST_UNSUBSCRIBE_PRESENT")
        if ("list-id" in headers) add("HEADER_LIST_ID_PRESENT")
        if ("precedence" in headers) add("HEADER_PRECEDENCE_PRESENT")
        if ("auto-submitted" in headers) add("HEADER_AUTO_SUBMITTED_PRESENT")
        if ("reply-to" in headers) add("HEADER_REPLY_TO_PRESENT")
    }

    private fun headerPromotionTags(mail: PropFirmMailInput): List<String> = buildList {
        val headers = mail.headers.mapKeys { it.key.lowercase(Locale.ROOT) }
        if ("list-unsubscribe" in headers) add("HEADER_LIST_UNSUBSCRIBE")
        if ("list-id" in headers) add("HEADER_LIST_ID")
        val precedence = headers["precedence"].orEmpty().lowercase(Locale.ROOT)
        if (precedence.split(',', ';', ' ').any { it == "bulk" }) add("HEADER_PRECEDENCE_BULK")
        if (precedence.split(',', ';', ' ').any { it == "list" }) add("HEADER_PRECEDENCE_LIST")
        if (isSpamTagged(mail.gmailLabels)) add("GMAIL_SPAM_LABEL")
        if (isPromotionsTagged(mail.gmailLabels)) add("GMAIL_PROMOTIONS_CATEGORY")
    }

    private fun marketingCopyTags(
        firm: PropFirmInfo,
        mail: PropFirmMailInput,
        subject: String,
        body: String
    ): List<String> = buildList {
        val sender = "${mail.senderEmail} ${mail.senderName} ${mail.headers.entries.firstOrNull {
            it.key.equals("reply-to", ignoreCase = true)
        }?.value.orEmpty()}"
        val visible = "$subject\n$body\n${mail.receiptText.orEmpty()}"

        if (MARKETING_SENDER.containsMatchIn(sender)) add("MARKETING_SENDER_IDENTITY")
        if (PROMO_COPY.containsMatchIn(visible)) add("PROMO_DISCOUNT_SALE_OR_CTA_COPY")
        if (HYPOTHETICAL_AMOUNT.containsMatchIn(visible)) add("PROMO_HYPOTHETICAL_OR_EARNINGS_CLAIM")
        if (PAYOUT_FEATURE_HYPE.containsMatchIn(visible)) add("PROMO_GENERIC_PAYOUT_FEATURE_CLAIM")
        if (AGGREGATE_PAYOUT_RESULTS.containsMatchIn(visible)) add("PROMO_AGGREGATE_OR_THIRD_PARTY_PAYOUT")
        if (NEWSLETTER_COPY.containsMatchIn(visible)) add("PROMO_NEWSLETTER_OR_FOOTER_COPY")
        if (THIRD_PARTY_PAYOUT_STORY.containsMatchIn(visible)) add("PROMO_THIRD_PARTY_PAYOUT_STORY")
        if (FIRST_PERSON_PAYOUT_STORY.containsMatchIn(visible)) add("PROMO_FIRST_PERSON_PAYOUT_STORY")

        val subjectLower = subject.lowercase(Locale.ROOT)
        val safeFirmFragments = firm.marketingSubjectFragments.filterNot {
            it in setOf("%", "code", "off", "free ", "this week")
        }
        if (safeFirmFragments.any { fragment ->
                fragment.isNotBlank() && subjectLower.contains(fragment.lowercase(Locale.ROOT))
            }
        ) add("REGISTRY_MARKETING_SUBJECT_FRAGMENT")
    }

    private fun purchaseEvidence(subject: String, body: String, receiptText: String): PurchaseEvidence {
        val cleanReceipt = EmailBodySanitizer.forAmountExtraction(receiptText)
        val allText = "$subject\n$body\n$cleanReceipt"
        val intentMatch = PURCHASE_INTENT.find(allText)
        val receipt = PropFirmReceiptParser.parse(cleanReceipt)
        val bodyAmount = findChargedTotal("$subject\n$body")
        val receiptTotalContext = findChargedTotal(cleanReceipt)
        val receiptAmount = receipt?.totalUsd
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let {
                AmountMatch(
                    amount = it,
                    excerpt = receiptTotalContext?.excerpt,
                    source = "receipt",
                    ruleTag = receiptTotalContext?.ruleTag ?: "RECEIPT_TOTAL_AMOUNT_LABEL"
                )
            }
        val amount = bodyAmount ?: receiptAmount
        val idMatch = PURCHASE_OR_PAYMENT_ID.find(allText)
        val receiptId = receipt?.receiptId
        val id = idMatch?.value ?: receiptId
        val methodMatch = PAYMENT_METHOD.find(allText)
        val verified = intentMatch != null && amount != null && id != null && methodMatch != null
        val kind = if (RESET_HINTS.any { allText.contains(it, ignoreCase = true) }) {
            PropFirmPaymentKind.RESET
        } else {
            PropFirmPaymentKind.PURCHASE
        }
        val amountSource = if (bodyAmount == null && receiptAmount != null) {
            PropFirmPaymentSource.RECEIPT
        } else {
            null
        }
        val ruleTags = buildList {
            if (intentMatch != null) add("PURCHASE_INTENT_PATTERN")
            if (idMatch != null) add("ORDER_INVOICE_OR_TRANSACTION_ID_PATTERN")
            else if (receiptId != null) add("RECEIPT_IDENTIFIER_PATTERN")
            if (methodMatch != null) add("PAYMENT_METHOD_PATTERN")
            amount?.ruleTag?.let(::add)
        }
        return PurchaseEvidence(
            isVerified = verified,
            amount = amount,
            paymentKind = kind,
            amountSource = amountSource,
            hasIntent = intentMatch != null,
            hasId = id != null,
            hasMethod = methodMatch != null,
            ruleTags = ruleTags
        )
    }

    private fun findSettledPayoutAmount(subject: String, body: String): AmountMatch? {
        val combined = "$subject\n$body"
        for ((index, pattern) in SETTLED_PAYOUT_AMOUNT_PATTERNS.withIndex()) {
            val match = pattern.find(combined) ?: continue
            val raw = match.groups[1]?.value ?: continue
            val amountRange = match.groups[1]?.range
            val amount = parseUsd(raw)?.takeIf { it.isFinite() && it > 0.0 } ?: continue
            return AmountMatch(
                amount = amount,
                excerpt = excerptAround(combined, amountRange),
                source = "message",
                ruleTag = "SETTLED_PAYOUT_AMOUNT_PATTERN_${index + 1}"
            )
        }
        return null
    }

    private fun findPendingPayoutAmount(subject: String, body: String): AmountMatch? {
        val combined = "$subject\n$body"
        if (!isPersonalPendingPayout(combined)) return null
        val match = PENDING_PAYOUT_AMOUNT.find(combined) ?: return null
        val raw = match.groups[1]?.value ?: return null
        val amount = parseUsd(raw)?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return AmountMatch(
            amount = amount,
            excerpt = excerptAround(combined, match.groups[1]?.range),
            source = "message",
            ruleTag = "PENDING_PAYOUT_AMOUNT_PATTERN"
        )
    }

    private fun findChargedTotal(text: String): AmountMatch? {
        for ((index, pattern) in CHARGED_TOTAL_PATTERNS.withIndex()) {
            val match = pattern.find(text) ?: continue
            val raw = match.groups[1]?.value ?: continue
            val amount = parseUsd(raw)?.takeIf { it.isFinite() && it > 0.0 } ?: continue
            return AmountMatch(
                amount = amount,
                excerpt = excerptAround(text, match.groups[1]?.range),
                source = "message",
                ruleTag = "CHARGED_TOTAL_PATTERN_${index + 1}"
            )
        }
        return null
    }

    private fun findReviewCandidateAmount(subject: String, body: String): AmountMatch? {
        val combined = "$subject\n$body"
        val match = REVIEW_AMOUNT_LABEL.find(combined) ?: return null
        val amount = parseUsd(match.groupValues[1])?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return AmountMatch(
            amount = amount,
            excerpt = excerptAround(combined, match.groups[1]?.range),
            source = "review",
            ruleTag = "REVIEW_AMOUNT_LABEL_PATTERN"
        )
    }

    private fun structuralPayoutProofTags(subject: String, body: String): List<String> {
        val text = "$subject\n$body"
        return buildList {
            if (PAYOUT_OR_TRANSACTION_ID.containsMatchIn(text)) add("STRUCTURAL_PAYOUT_OR_TRANSACTION_ID")
            if (PAYOUT_METHOD.containsMatchIn(text)) add("STRUCTURAL_PAYOUT_METHOD")
            if (SETTLED_DATE.containsMatchIn(text)) add("STRUCTURAL_EXACT_SETTLED_DATE")
        }
    }

    private fun classifyLifecycleKind(subject: String, body: String): PropFirmEventKind {
        val text = "$subject\n$body".lowercase(Locale.ROOT)
        val loweredSubject = subject.lowercase(Locale.ROOT)
        return when {
            BREACH_HINTS.any { text.contains(it) } -> PropFirmEventKind.BREACH
            PHASE_FAILED_HINTS.any { loweredSubject.contains(it) } -> PropFirmEventKind.PHASE_FAILED
            PHASE_PASSED_HINTS.any { loweredSubject.contains(it) } -> PropFirmEventKind.PHASE_PASSED
            ACCOUNT_CREATED_HINTS.any { loweredSubject.contains(it) } -> PropFirmEventKind.ACCOUNT_CREATED
            else -> PropFirmEventKind.OTHER
        }
    }

    private fun isInformationalMail(
        subject: String,
        body: String,
        mail: PropFirmMailInput
    ): Boolean = INFO_ONLY_MARKERS.containsMatchIn("$subject\n$body") ||
        mail.headers.keys.any { it.equals("auto-submitted", ignoreCase = true) }

    private fun isPersonalPendingPayout(text: String): Boolean =
        PERSONAL_PENDING_PAYOUT.containsMatchIn(text) &&
            !PAYOUT_FEATURE_HYPE.containsMatchIn(text) &&
            !AGGREGATE_PAYOUT_RESULTS.containsMatchIn(text) &&
            !THIRD_PARTY_PAYOUT_STORY.containsMatchIn(text) &&
            !FIRST_PERSON_PAYOUT_STORY.containsMatchIn(text)

    private fun hasFinancialIntent(text: String): Boolean =
        PAYOUT_CONTEXT.containsMatchIn(text) || PURCHASE_INTENT.containsMatchIn(text) ||
            CHARGED_TOTAL_PATTERNS.any { it.containsMatchIn(text) }

    private fun extractPhase(haystack: String, subject: String): PropFirmPhaseHint? {
        if (FUNDED_HINTS.any { subject.contains(it) }) return PropFirmPhaseHint.FUNDED
        if (subject.contains("practitioner") || subject.contains("phase 2") ||
            subject.contains("phase two") || subject.contains("verification")
        ) return PropFirmPhaseHint.PHASE_2
        if (subject.contains("student") || subject.contains("phase 1") ||
            subject.contains("phase one") || subject.contains("evaluation")
        ) return PropFirmPhaseHint.PHASE_1
        if (haystack.contains("funded account")) return PropFirmPhaseHint.FUNDED
        return null
    }

    private fun extractProgram(subject: String, body: String): String? =
        PROGRAM_HINTS.firstOrNull { subject.contains(it, ignoreCase = true) }
            ?: PROGRAM_HINTS.firstOrNull { body.contains(it, ignoreCase = true) }

    private fun extractRuleName(body: String): String? =
        RULE_LINE.find(body)?.groupValues?.getOrNull(1)?.trim()
            ?.trimEnd('.', '!', ',', ' ')
            ?.takeIf { it.isNotEmpty() }
            ?: RULE_KEYWORDS.firstOrNull { body.contains(it, ignoreCase = true) }

    /** Returns at most 80 characters centered on the amount for privacy-conscious diagnostics. */
    private fun excerptAround(text: String, range: IntRange?, maxCharacters: Int = 80): String? {
        if (range == null || text.isEmpty()) return null
        val width = maxCharacters.coerceAtLeast(range.last - range.first + 1)
            .coerceAtMost(text.length)
        val center = (range.first + range.last + 1) / 2
        val start = (center - width / 2).coerceAtLeast(0)
        val end = (start + width).coerceAtMost(text.length)
        val adjustedStart = (end - width).coerceAtLeast(0)
        return text.substring(adjustedStart, end)
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxCharacters)
    }

    private fun parseUsd(raw: String): Double? =
        raw.replace(",", "").replace("$", "").replace("USD", "", ignoreCase = true).trim().toDoubleOrNull()

    private data class AmountMatch(
        val amount: Double,
        val excerpt: String?,
        val source: String,
        val ruleTag: String? = null
    )

    private data class PurchaseEvidence(
        val isVerified: Boolean,
        val amount: AmountMatch?,
        val paymentKind: PropFirmPaymentKind,
        val amountSource: String?,
        val hasIntent: Boolean,
        val hasId: Boolean,
        val hasMethod: Boolean,
        val ruleTags: List<String>
    )

    private companion object {
        val AUDIT_HEADER_NAMES = listOf(
            "list-unsubscribe", "list-id", "precedence", "auto-submitted", "reply-to"
        )
        val TRANSACTIONAL_SUBJECT_HINTS = listOf(
            "order confirmation", "order confirmed", "payment receipt", "invoice paid",
            "invoice #", "payment successful", "purchase confirmed", "account details",
            "account is ready", "credentials", "phase passed", "phase failed", "rule breach",
            "breach", "account created", "login details", "account password"
        )
        val PURCHASE_INTENT = Regex(
            """(?i)\b(?:order\s+confirmation|order\s+confirmed|purchase\s+(?:receipt|confirmation|confirmed)|payment\s+(?:receipt|confirmation|received|successful|confirmed)|invoice\s+(?:paid|receipt|confirmation)|charged\s+successfully|we\s+received\s+your\s+payment|(?:thanks|thank\s+you)\s+for\s+purchasing|(?:successfully\s+)?purchased|(?:new\s+)?(?:plan|challenge|account)\s+purchase)\b"""
        )
        val PAYOUT_CONTEXT = Regex("""(?i)\b(?:payout|withdrawal)\b""")
        val PAYOUT_RECEIPT_TEMPLATE = Regex(
            """(?is)\b(?:(?:payout|withdrawal)\s+(?:transaction\s+)?(?:receipt|confirmation|statement)|(?:receipt|confirmation|statement)\s+(?:for|of)\s+your\s+(?:payout|withdrawal)|transaction\s+(?:receipt|confirmation)\b.{0,80}\b(?:payout|withdrawal))\b"""
        )
        val SETTLED_DATE = Regex(
            """(?i)(?:\b(?:settled|paid|transferred|deposited)\s+(?:on|date\s*[:=]?)\s+(?:\d{4}-\d{2}-\d{2}|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|[A-Z][a-z]+\s+\d{1,2},?\s+\d{4})\b|\b(?:settlement|payout|withdrawal|transfer|payment)\s+date\s*[:=]\s*(?:\d{4}-\d{2}-\d{2}|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|[A-Z][a-z]+\s+\d{1,2},?\s+\d{4})\b)"""
        )
        val PAYOUT_OR_TRANSACTION_ID = Regex(
            """(?i)\b(?:transaction|payout|withdrawal|payment)\s*(?:(?:id|no\.?|number|reference|identifier)|#)\s*[:#=\-]?\s*[A-Z0-9][A-Z0-9\-]{4,}\b"""
        )
        val PURCHASE_OR_PAYMENT_ID = Regex(
            """(?i)\b(?:transaction|payment|invoice|order|receipt|purchase)\s*(?:(?:id|no\.?|number|reference|identifier)|#)\s*[:#=\-]?\s*[A-Z0-9][A-Z0-9\-]{4,}\b"""
        )
        val PAYOUT_METHOD = Regex(
            """(?i)\b(?:(?:payout|withdrawal|payment|transfer)\s+(?:(?:method|destination)\s*[:=]?\s*|(?:via|to|through)\s+)|(?:sent|paid|transferred|deposited)\s+(?:via|to)\s+)(?:Rise|USDT|USDC|TRC20|ERC20|bank\s+(?:wire|transfer)|wire\s+transfer|Payoneer|Deel|Wise)\b"""
        )
        val PAYMENT_METHOD = Regex(
            """(?i)(?:\b(?:payment\s+method|payment\s+type|method)\s*[:=]?\s*(?:Visa|Mastercard|American\s+Express|Amex|credit\s+card|debit\s+card|PayPal|Stripe|Crypto|USDT|USDC|Bitcoin|bank\s+(?:wire|transfer)|wire\s+transfer|Rise|Payoneer|Deel|Wise)\b|\bpaid\s+(?:via|with)\s+(?:Visa|Mastercard|American\s+Express|Amex|credit\s+card|debit\s+card|PayPal|Stripe|Crypto|USDT|USDC|Bitcoin|bank\s+(?:wire|transfer)|wire\s+transfer|Rise|Payoneer|Deel|Wise)\b|\bcard\s+(?:ending\s+(?:in\s+)?)\d{4}\b)"""
        )
        val SETTLED_AMOUNT = "(?:USD\\s*)?\\$\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9,])"
        val SETTLED_PAYOUT_AMOUNT_PATTERNS = listOf(
            Regex(
                """(?is)\b(?:your|my)\s+(?:(?:net|gross)\s+)?(?:payout|withdrawal)(?:\s+(?:amount|total))?\s+(?:of\s*)?$SETTLED_AMOUNT\b.{0,100}\b(?:(?:has|was|is)\s+)?(?:sent|completed|paid|transferred|settled|deposited|received)\b"""
            ),
            Regex(
                """(?is)\b(?:your|my)\s+(?:(?:net|gross)\s+)?(?:payout|withdrawal)\s+(?:(?:has\s+been|was|is)\s+)?(?:sent|completed|paid|transferred|settled|deposited|received)\b.{0,50}?\b(?:for|of)?\s*$SETTLED_AMOUNT\b"""
            ),
            Regex(
                """(?is)\b(?:your|my)\s+(?:(?:net|gross)\s+)?(?:payout|withdrawal)\s*[:=]\s*$SETTLED_AMOUNT\b.{0,50}\b(?:(?:was|has\s+been)\s+)?(?:sent|completed|paid|transferred|settled|deposited|received)\b"""
            ),
            Regex(
                """(?is)\b(?:we|we've|we\s+have)\s+(?:sent|completed|paid|transferred|settled|deposited)\s+(?:your|my)\s+(?:(?:net|gross)\s+)?(?:payout|withdrawal)(?:\s+(?:amount|total))?\s+(?:of\s*)?$SETTLED_AMOUNT\b"""
            ),
            Regex(
                """(?is)\b(?:you|your\s+account)\s+(?:have\s+)?(?:received|were\s+paid|got)\s+$SETTLED_AMOUNT\b.{0,50}\b(?:payout|withdrawal)\b"""
            )
        )
        val PERSONAL_PENDING_PAYOUT = Regex(
            """(?is)\b(?:your|my)\s+(?:payout|withdrawal)\b.{0,120}\b(?:pending|requested|request\s+(?:received|submitted)|being\s+reviewed|under\s+review|approved)\b"""
        )
        val PERSONAL_PENDING_REQUEST = Regex(
            """(?is)\b(?:your|my)\s+(?:payout|withdrawal)\b.{0,120}\b(?:pending|requested|request\s+(?:received|submitted)|being\s+reviewed|under\s+review)\b"""
        )
        val PENDING_PAYOUT_AMOUNT = Regex(
            """(?is)\b(?:your\s+)?(?:payout|withdrawal)\b.{0,100}?(?:USD\s*)?\$\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?![0-9,])"""
        )
        val CHARGED_TOTAL_PATTERNS = listOf(
            Regex(
                """(?i)\b(?:total\s+amount|total\s+(?:charged|paid|due)|amount\s+(?:charged|paid)|charged\s+total|charge\s+amount|invoice\s+total|order\s+total|purchase\s+total|payment\s+total)\s*(?::|=|of|is)?\s*(?:USD\s*)?\$\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?![0-9,])"""
            ),
            Regex(
                """(?i)\b(?:amount\s+paid|paid\s+amount|amount\s+charged|charged\s+amount)\s*(?::|=|of|is)?\s*(?:USD\s*)?\$\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?![0-9,])"""
            )
        )
        val REVIEW_AMOUNT_LABEL = Regex(
            """(?i)\b(?:amount|net|gross|total|value)\s*(?:amount)?\s*(?::|=|is|of)?\s*(?:USD\s*)?\$\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
        )
        val MARKETING_SENDER = Regex(
            """(?i)\b(?:marketing|newsletter|newsletters|promo|promotions|campaign|offers|mailer|affiliate)\b"""
        )
        val PROMO_COPY = Regex(
            """(?i)\b(?:\d{1,3}(?:[.,]\d+)?\s?%\s*(?:off|discount)|save\s+\d{1,3}(?:[.,]\d+)?\s?%|coupon(?:\s+code)?|promo(?:tion)?\s+code|discount\s+code|bogo|buy\s+one\s+get\s+one|flash\s+sale|limited[-\s]+time\s+(?:offer|deal)|sale\s+ends|buy\s+now|complete\s+(?:your\s+)?checkout|abandoned\s+cart|free\s+(?:retry|reset|account)|(?:new\s+)?challenge\s+launch|refer\s+a\s+friend|referral\s+program|affiliate\s+program|giveaway|claim\s+your\s+(?:free|discount|offer))\b"""
        )
        val HYPOTHETICAL_AMOUNT = Regex(
            """(?is)\b(?:earn|make|win|up\s+to|get\s+a|access\s+up\s+to|funded\s+account\s+for)\b.{0,80}(?:USD\s*)?\$\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?"""
        )
        val PAYOUT_FEATURE_HYPE = Regex(
            """(?i)\b(?:(?:fast|instant|weekly|bi[- ]weekly|daily|on[- ]demand|average|guaranteed|first)\s+payouts?|payout\s+split|first\s+payout\s+guarantee|payouts?\s+up\s+to)\b"""
        )
        val AGGREGATE_PAYOUT_RESULTS = Regex(
            """(?is)(?:\b(?:traders?|clients?|users?)\s+(?:were\s+)?paid\s+out\b.{0,80}(?:USD\s*)?\$?\s*[0-9][0-9,.]*\s*[KMB]?|(?:USD\s*)?\$\s*[0-9][0-9,.]*\s*[KMB]?\+?\s*(?:paid\s+out|rewarded|in\s+payouts?)\b.{0,40}\b(?:this\s+week|this\s+month|year|to\s+date|so\s+far|lifetime)?\b|\b(?:top\s+\d+\s+)?payouts?\s+(?:of\s+the\s+week|of\s+the\s+month|to\s+date|so\s+far)\b)"""
        )
        val THIRD_PARTY_PAYOUT_STORY = Regex(
            """(?is)\b(?:his|her|their|a\s+trader|another\s+trader|one\s+trader|trader\s+from\s+[A-Z][a-z]+|payout\s+(?:was\s+)?received\s+by\s+(?:a|the|another)\s+trader|our\s+(?:first\s+)?trader|trader['’]?s?\s+payout|case\s+study|customer\s+story)\b"""
        )
        val FIRST_PERSON_PAYOUT_STORY = Regex(
            """(?is)\bmy\s+(?:(?:first|last|recent)\s+)?(?:prop(?:\s+firm)?\s+)?(?:payout|withdrawal)\b.{0,100}\b(?:what['’]?s\s+next|story|journey|interview|case\s+study|episode|featured|watch|video)\b"""
        )
        val NEWSLETTER_COPY = Regex(
            """(?i)\b(?:newsletter|weekly\s+digest|view\s+in\s+(?:your\s+)?browser|manage\s+preferences|update\s+preferences|unsubscribe|email\s+preferences|you\s+are\s+receiving\s+this\s+(?:email|message))\b"""
        )
        val INFO_ONLY_MARKERS = Regex(
            """(?i)\b(?:welcome|registration|registered|verify\s+your\s+email|email\s+verification|kyc|dashboard|login\s+details|account\s+overview|feature\s+update|platform\s+update|terms\s+update)\b"""
        )
        val BREACH_HINTS = listOf("rule breached", "breach", "violation")
        val PHASE_PASSED_HINTS = listOf(
            "phase passed", "phase 1 passed", "phase 2 passed", "student phase passed",
            "phase completed", "passed your phase", "successfully completed"
        )
        val PHASE_FAILED_HINTS = listOf("phase failed", "did not pass", "failed your phase")
        val ACCOUNT_CREATED_HINTS = listOf(
            "account details", "account is ready", "credentials are ready", "account created",
            "account password", "account credentials", "login credentials", "account ready"
        )
        val FUNDED_HINTS = listOf("funded account", "master account", "live account", "funded phase")
        val RESET_HINTS = listOf("reset", "retry", "re-enter", "upgrade")
        val BRACKET_REF = Regex("""\[(\d{5,})\]""")
        val ACCOUNT_REF = Regex("""(?i)account\s*(?:#|no\.?|number)?\s*([A-Z]?\d{5,})""")
        val ACCOUNT_REF_SUBJECT = Regex("""\[\d{6,}\]""")
        val SIZE_IN_SUBJECT = Regex("""\$([\d,]{4,})\s*account""", RegexOption.IGNORE_CASE)
        val PENDING_PAYOUT_WORD = Regex(
            """(?i)\b(?:pending|requested|request\s+(?:received|submitted)|being\s+reviewed|under\s+review|approved)\b"""
        )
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
