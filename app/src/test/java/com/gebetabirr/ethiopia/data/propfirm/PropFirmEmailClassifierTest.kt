package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PropFirmEmailClassifierTest {

    private val classifier = PropFirmEmailClassifier()

    private fun mail(
        sender: String = "FundingPips <no-reply@fundingpips.com>",
        subject: String,
        body: String = "",
        date: Long = 1_700_000_000_000L,
        receiptText: String? = null,
        gmailLabels: String = "",
        headers: Map<String, String> = emptyMap()
    ) = PropFirmMailInput(
        sourceEmailKey = "test|$subject",
        senderEmail = sender.substringAfter('<').substringBefore('>'),
        senderName = sender.substringBefore('<').trim(),
        subject = subject,
        body = body,
        occurredAt = date,
        receiptText = receiptText,
        gmailLabels = gmailLabels,
        headers = headers
    )

    private data class FirmCase(val code: String, val sender: String)

    private val auditedFirms = listOf(
        FirmCase("ALPHA_TRADER", "Alpha Trader <info@alphatraderfutures.com>"),
        FirmCase("ALPHA_FUNDED", "Alpha Funded <info@alphafunded.com>"),
        FirmCase("BRIGHT_FUNDED", "BrightFunded <support@brightfunded.com>"),
        FirmCase("FINTONEI", "Fintokei <support@fintokei.com>"),
        FirmCase("FUNDEDNEXT", "FundedNext <updates@fundednext.com>"),
        FirmCase("THE5ERS", "The 5%ers <support@the5ers.com>")
    )

    @Test
    fun `phase one account details is an account creation with reference`() {
        val result = classifier.classify(
            mail(
                subject = "[20137862] Phase 1 account details",
                body = "your FundingPips 2 Step account #20137862 has been successfully created."
            )
        )

        assertEquals(PropFirmEventKind.ACCOUNT_CREATED, result?.kind)
        assertEquals("20137862", result?.accountRef)
        assertEquals("FUNDINGPIPS", result?.firmCode)
    }

    @Test
    fun `order confirmation without transaction proof stays review only`() {
        val result = classifier.classify(
            mail(subject = "Order confirmation", body = "Thank you for your recent purchase of a challenge.")
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, result?.emailClassification)
        assertTrue(result?.requiresReview == true)
    }

    @Test
    fun `rule breach reports the breached rule`() {
        val result = classifier.classify(
            mail(
                subject = "[20137862] Trading rule breached",
                body = "your account 20137862 has breached Maximum Daily Loss Exceeded!"
            )
        )

        assertEquals(PropFirmEventKind.BREACH, result?.kind)
        assertEquals("20137862", result?.accountRef)
        assertTrue(result?.ruleName?.contains("Maximum Daily Loss") == true)
    }

    @Test
    fun `student phase passed is a phase pass`() {
        val result = classifier.classify(
            mail(
                subject = "[11608032] Student phase passed",
                body = "you have successfully completed the FundingPips Student phase."
            )
        )

        assertEquals(PropFirmEventKind.PHASE_PASSED, result?.kind)
        assertEquals("11608032", result?.accountRef)
    }

    @Test
    fun `payout requires personal settlement amount and structural proof`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your payout of \$51,548 was sent",
                body = "Transaction ID: TXN-AB12345."
            )
        )

        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
        assertEquals(51_548.0, result?.amountUsd ?: 0.0, 0.01)
        assertEquals("FTMO", result?.firmCode)
        assertTrue(result?.reasonTags?.contains("SETTLED_PAYOUT_AMOUNT_PATTERN_1") == true)
        assertTrue((result?.amountEvidenceExcerpt?.length ?: 0) <= 80)
    }

    @Test
    fun `Alpha Trader and Alpha Funded without transaction evidence stay nonfinancial`() {
        val messages = listOf(
            mail(
                sender = "Alpha Funded <Info@alphatraderfutures.com>",
                subject = "Your \$51,548 Payout Approved",
                body = "Your payout has been approved."
            ),
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Payout Approved",
                body = "Your payout has been approved."
            ),
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Your \$51,548 Payout Has Been Sent",
                body = "Your payout has been sent."
            ),
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Order confirmation",
                body = "Thank you for your purchase."
            ),
            mail(
                sender = "Alpha Funded <Info@alphatraderfutures.com>",
                subject = "Payment receipt",
                body = "Total: \$250.00"
            )
        )

        messages.forEach { message ->
            val result = classifier.classify(message)
            assertEquals("subject: ${message.subject}", "ALPHA_TRADER", result?.firmCode)
            assertTrue(
                "subject: ${message.subject}",
                result?.kind != PropFirmEventKind.PURCHASE && result?.kind != PropFirmEventKind.PAYOUT
            )
            assertNull("subject: ${message.subject}", result?.paymentKind)
            assertNull("subject: ${message.subject}", result?.announcedPayoutUsd)
        }
    }

    @Test
    fun `target firm approval processing newsletter and trader story mail never become payouts`() {
        data class Candidate(
            val firmCode: String,
            val sender: String,
            val subject: String,
            val body: String,
            val labels: String = "",
            val headers: Map<String, String> = emptyMap()
        )

        val candidates = listOf(
            Candidate(
                "ALPHA_TRADER",
                "Alpha Funded <Info@alphatraderfutures.com>",
                "Your \$6,761,315.00 Payout Approved",
                "Important account security information. Your balance and withdrawal records are protected.",
                labels = "SPAM,Category Updates",
                headers = mapOf("list-unsubscribe" to "present")
            ),
            Candidate(
                "ALPHA_TRADER",
                "Alpha Trader Firm <Info@alphatraderfutures.com>",
                "Your Futures Payout Is Approved",
                "Important Account and Security Information. Your account balance and withdrawal records are protected.",
                labels = "Category Personal",
                headers = mapOf("list-unsubscribe" to "present")
            ),
            Candidate(
                "ALPHA_TRADER",
                "Alpha Funded <Info@alphatraderfutures.com>",
                "\$51,548 Payout Approved",
                "Important Account and Security Information. Your account balance and withdrawal records are protected.",
                labels = "Category Personal",
                headers = mapOf("list-unsubscribe" to "present")
            ),
            Candidate(
                "ALPHA_FUNDED",
                "Alpha Funded <info@alphafunded.com>",
                "\$51,548 Payout Approved",
                "Your payout has been approved. No transfer was sent."
            ),
            Candidate(
                "BRIGHT_FUNDED",
                "BrightFunded Support <support@brightfunded.com>",
                "Your Payout is being processed!",
                "Countless traders receive this email weekly. Want weekly payouts and fast processing? Use code FEB20 for 20% off.",
                labels = "Category Promotions"
            ),
            Candidate(
                "FINTONEI",
                "Fintokei <marketing@fintokei.com>",
                "How to double your payout chances?",
                "Learn tips for more payouts in our newsletter. Use a promo code today.",
                labels = "Category Promotions"
            ),
            Candidate(
                "FUNDEDNEXT",
                "FundedNext <updates@fundednext.com>",
                "\$22,979.99 Payout Sent - Scan and See!",
                "A payout was received by a trader from Nigeria. It is the result of his focus and consistency. Scan and see for yourself. Payout Certificate. Payout Transaction."
            ),
            Candidate(
                "THE5ERS",
                "The 5%ers <updates@the5ers.com>",
                "5ers O'clock - \$6,155 Withdrawal: \$125K Funded Interview",
                "Another trader shares a withdrawal story in this weekly interview.",
                headers = mapOf("list-id" to "newsletter")
            )
        )

        candidates.forEach { candidate ->
            val result = classifier.classify(
                mail(
                    sender = candidate.sender,
                    subject = candidate.subject,
                    body = candidate.body,
                    gmailLabels = candidate.labels,
                    headers = candidate.headers
                )
            )
            assertEquals(candidate.firmCode, result?.firmCode)
            assertNull("${candidate.firmCode}: ${candidate.subject}", result?.paymentKind)
            assertTrue(
                "${candidate.firmCode}: ${candidate.subject}",
                result?.emailClassification != PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING
            )
            assertTrue(
                "${candidate.firmCode}: ${candidate.subject}",
                result?.emailClassification != PropFirmEmailClassification.REAL_PAYOUT
            )
            assertTrue("${candidate.firmCode}: ${candidate.subject}", result?.kind != PropFirmEventKind.PAYOUT)
        }
    }

    @Test
    fun `sales checkout nudges and incomplete Alpha Bright and Fintokei notices never become purchases`() {
        val candidates = listOf(
            Triple(
                "ALPHA_TRADER",
                "Alpha Trader <info@alphatraderfutures.com>",
                mail(
                    sender = "Alpha Trader <info@alphatraderfutures.com>",
                    subject = "Funded account for \$150 - 20% off",
                    body = "Buy now and complete your checkout today."
                )
            ),
            Triple(
                "ALPHA_FUNDED",
                "Alpha Funded <info@alphafunded.com>",
                mail(
                    sender = "Alpha Funded <info@alphafunded.com>",
                    subject = "Payment receipt",
                    body = "Total: \$250.00"
                )
            ),
            Triple(
                "BRIGHT_FUNDED",
                "BrightFunded <support@brightfunded.com>",
                mail(
                    sender = "BrightFunded <support@brightfunded.com>",
                    subject = "Credit Card Payment Experience Update",
                    body = "We are improving checkout. A challenge account costs \$250. Start today."
                )
            ),
            Triple(
                "FINTONEI",
                "Fintokei <support@fintokei.com>",
                mail(
                    sender = "Fintokei <support@fintokei.com>",
                    subject = "Abandoned cart: complete your checkout",
                    body = "Use coupon code RETRY to return to your challenge cart."
                )
            )
        )

        candidates.forEach { (firmCode, _, message) ->
            val result = classifier.classify(message)
            assertTrue("$firmCode: ${message.subject}", result?.paymentKind != PropFirmPaymentKind.PURCHASE)
            assertTrue(
                "$firmCode: ${message.subject}",
                result?.emailClassification != PropFirmEmailClassification.PURCHASE_OR_FEE
            )
        }
    }

    @Test
    fun `all target firms still accept personal settled payouts with transaction proof`() {
        auditedFirms.forEach { firm ->
            val result = classifier.classify(
                mail(
                    sender = firm.sender,
                    subject = "Your payout of \$1,250.00 was sent",
                    body = "Transaction ID: TXN-AB12345."
                )
            )

            assertEquals(firm.code, result?.firmCode)
            assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
            assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
            assertEquals(PropFirmEmailClassification.REAL_PAYOUT, result?.emailClassification)
            assertEquals(1_250.0, result?.amountUsd ?: 0.0, 0.001)
            assertTrue(result?.reasonTags?.contains("STRUCTURAL_PAYOUT_OR_TRANSACTION_ID") == true)
            assertTrue((result?.amountEvidenceExcerpt?.length ?: 0) <= 80)
        }
    }

    @Test
    fun `an exact settlement date or labeled payout method is structural proof`() {
        val byDate = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Your payout of \$720.00 was sent",
                body = "Settlement date: 2026-12-10."
            )
        )
        assertEquals(PropFirmPaymentKind.PAYOUT, byDate?.paymentKind)
        assertTrue(byDate?.reasonTags?.contains("STRUCTURAL_EXACT_SETTLED_DATE") == true)

        val byMethod = classifier.classify(
            mail(
                sender = "The 5%ers <support@the5ers.com>",
                subject = "Your payout of \$720.00 was sent",
                body = "Payout method: Wise."
            )
        )
        assertEquals(PropFirmPaymentKind.PAYOUT, byMethod?.paymentKind)
        assertTrue(byMethod?.reasonTags?.contains("STRUCTURAL_PAYOUT_METHOD") == true)
    }

    @Test
    fun `invoice or order identifiers do not qualify as payout transaction proof`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your payout of \$720.00 was sent",
                body = "Invoice ID: INV-AB12345."
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, result?.emailClassification)
        assertNull(result?.paymentKind)
    }

    @Test
    fun `a first person personal payout is allowed unless it reads like a story`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "My payout of \$720.00 was sent",
                body = "Transaction ID: TXN-AB12345."
            )
        )

        assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
        assertEquals(PropFirmEmailClassification.REAL_PAYOUT, result?.emailClassification)
    }

    @Test
    fun `bulk headers block payout claims unless an explicit receipt template has full proof`() {
        val bulkHeaders = mapOf("list-unsubscribe" to "present", "precedence" to "bulk")
        val claim = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Your payout of \$1,250.00 was sent",
                body = "Transaction ID: TXN-AB12345.",
                headers = bulkHeaders
            )
        )
        assertNull(claim?.paymentKind)

        val receipt = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Your payout of \$1,250.00 was sent",
                body = "Payout receipt. Transaction ID: TXN-AB12345.",
                headers = bulkHeaders
            )
        )
        assertEquals(PropFirmPaymentKind.PAYOUT, receipt?.paymentKind)
        assertTrue(
            receipt?.reasonTags?.contains("VERIFIED_PAYOUT_RECEIPT_TEMPLATE_OVERRIDES_BULK_HEADER") == true
        )
    }

    @Test
    fun `all target firms accept a purchase only with order evidence identifier method and charged total`() {
        auditedFirms.forEach { firm ->
            val result = classifier.classify(
                mail(
                    sender = firm.sender,
                    subject = "Order confirmation",
                    body = "Invoice Number: INV-AB12345. Payment Method: Visa ending in 4242. Total Charged: \$199.00."
                )
            )

            assertEquals(firm.code, result?.firmCode)
            assertEquals(PropFirmEventKind.PURCHASE, result?.kind)
            assertEquals(PropFirmPaymentKind.PURCHASE, result?.paymentKind)
            assertEquals(PropFirmEmailClassification.PURCHASE_OR_FEE, result?.emailClassification)
            assertEquals(199.0, result?.amountUsd ?: 0.0, 0.001)
            assertTrue(result?.reasonTags?.contains("PURCHASE_INTENT_PATTERN") == true)
            assertTrue(result?.reasonTags?.contains("ORDER_INVOICE_OR_TRANSACTION_ID_PATTERN") == true)
            assertTrue(result?.reasonTags?.contains("PAYMENT_METHOD_PATTERN") == true)
            assertTrue(result?.reasonTags?.contains("CHARGED_TOTAL_PATTERN_1") == true)
            assertTrue((result?.amountEvidenceExcerpt?.length ?: 0) <= 80)
        }
    }

    @Test
    fun `purchase intent alone cannot replace the charged total identifier or payment method`() {
        val incomplete = listOf(
            "Invoice Number: INV-AB12345. Payment Method: Visa ending in 4242.",
            "Invoice Number: INV-AB12345. Total Charged: \$199.00.",
            "Payment Method: Visa ending in 4242. Total Charged: \$199.00."
        )

        incomplete.forEach { body ->
            val result = classifier.classify(
                mail(sender = "The 5%ers <support@the5ers.com>", subject = "Order confirmation", body = body)
            )
            assertNull(result?.paymentKind)
            assertTrue(result?.emailClassification != PropFirmEmailClassification.PURCHASE_OR_FEE)
        }
    }

    @Test
    fun `purchased language is recognized but a missing receipt payment method blocks totals`() {
        val receiptWithoutMethod = """
            Invoice Number: INV-AB12345
            Invoice of (USD)
            Total $122.57
        """.trimIndent()
        val common = mail(
            sender = "FundedNext <notification@fundednext.com>",
            subject = "FundedNext - New plan purchase",
            body = "Thanks for purchasing our plan. You have successfully purchased a challenge.",
            receiptText = receiptWithoutMethod
        )

        val reviewOnly = classifier.classify(common)
        assertEquals(PropFirmEventKind.OTHER, reviewOnly?.kind)
        assertNull(reviewOnly?.paymentKind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, reviewOnly?.emailClassification)
        assertTrue(reviewOnly?.requiresReview == true)

        val verified = classifier.classify(
            common.copy(receiptText = "$receiptWithoutMethod\nPayment Method: Visa")
        )
        assertEquals(PropFirmEventKind.PURCHASE, verified?.kind)
        assertEquals(PropFirmEmailClassification.PURCHASE_OR_FEE, verified?.emailClassification)
        assertEquals(122.57, verified?.amountUsd ?: 0.0, 0.001)
    }

    @Test
    fun `pending withdrawal without an amount stays a review-only request`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Your Withdrawal Is Pending",
                body = "Your withdrawal request is being reviewed.",
                gmailLabels = "Category Promotions",
                headers = mapOf("list-unsubscribe" to "present")
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertNull(result?.amountUsd)
        assertEquals(PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING, result?.emailClassification)
        assertTrue(result?.requiresReview == true)
    }

    @Test
    fun `explicit pending request can retain an announced amount for review despite bulk tags`() {
        val classified = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Your withdrawal of \$482,490 is pending",
                body = "Your withdrawal request was received and is being reviewed.",
                gmailLabels = "Inbox,Category Promotions",
                headers = mapOf("list-unsubscribe" to "present", "precedence" to "bulk")
            )
        ) ?: error("expected a pending payout review")

        assertEquals(PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING, classified.emailClassification)
        assertEquals(482_490.0, classified.announcedPayoutUsd ?: 0.0, 0.01)
        assertNull(classified.amountUsd)
        assertTrue(classified.requiresReview)
        assertTrue(classified.reasonTags.contains("PERSONAL_PENDING_REQUEST_RETAINED_FOR_REVIEW"))

        val payment = classified.toPaymentEntityOrNull()
        assertEquals(482_490.0, payment?.amountUsd ?: 0.0, 0.01)
        assertTrue(payment?.amountUnconfirmed == true)
    }

    @Test
    fun `hard promotional copy suppresses a pending payout amount`() {
        val result = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Your withdrawal of \$482,490 is pending",
                body = "Your withdrawal request is being reviewed. Use coupon code SAVE20 for 20% off.",
                gmailLabels = "Category Promotions"
            )
        )

        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertEquals(PropFirmEmailClassification.AD_PROMO, result?.emailClassification)
        assertNull(result?.announcedPayoutUsd)
        assertNull(result?.paymentKind)
    }

    @Test
    fun `marketing mail from a prop firm is kept but filed as an ad`() {
        val result = classifier.classify(
            mail(
                subject = "\$47.5K. One trader. One week. 20% off 🎄",
                body = "Black Friday: 20% off all challenges."
            )
        )

        // Kept so the user can see what was excluded, but never counted as money.
        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.paymentKind)
        assertNull(result?.amountUsd)
    }

    @Test
    fun `visible unsubscribe footer keeps a payout newsletter out of financial review`() {
        val result = classifier.classify(
            mail(
                sender = "FundedNext <updates@fundednext.com>",
                subject = "Weekly payout update",
                body = "This week we look at payout trends.\n\nUnsubscribe from this newsletter."
            )
        )

        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(PropFirmEmailClassification.AD_PROMO, result?.emailClassification)
    }

    @Test
    fun `a transaction id in a quoted reply cannot qualify a payout`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your payout of \$720.00 was sent",
                body = "Thanks for the update.\n\nOn Tue, 10 Dec 2026 at 10:00, Support wrote:\nTransaction ID: TXN-AB12345."
            )
        )

        assertNull(result?.paymentKind)
        assertTrue(result?.emailClassification != PropFirmEmailClassification.REAL_PAYOUT)
    }

    @Test
    fun `free account giveaway is filed as an ad`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Trader Firm <Info@alphatraderfutures.com>",
                subject = "Claim Your 5th Free Account",
                body = "Grab your free account before midnight."
            )
        )

        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.paymentKind)
    }

    @Test
    fun `mail from an unregistered domain is ignored`() {
        val result = classifier.classify(
            mail(sender = "Someone <support@not-a-firm.example>", subject = "Order confirmation")
        )

        assertNull(result)
    }

    @Test
    fun `account size is read from credential subject but not counted as spend`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Important: Your \$2,000,000 Account Password ⚠️",
                body = "Here are your credentials."
            )
        )

        assertEquals(2_000_000.0, result?.accountSizeUsd ?: 0.0, 0.01)
        // An account size is not money the trader spent.
        assertNull(result?.amountUsd)
    }

    @Test
    fun `subdomains resolve to their registered firm`() {
        val result = classifier.classify(
            mail(sender = "FundingPips <we@mail.fundingpips.com>", subject = "Order confirmation")
        )

        assertEquals("FUNDINGPIPS", result?.firmCode)
    }

    @Test
    fun `non prop firm transactional mail is ignored`() {
        val result = classifier.classify(
            mail(sender = "Steam <noreply@steampowered.com>", subject = "New Steam Account Email Verification")
        )

        assertNull(result)
    }

    @Test
    fun `transactional detection still accepts known account subjects`() {
        val firm = com.gebetabirr.ethiopia.data.registry.PropFirmRegistry.fromCode("FUNDINGPIPS")!!
        assertTrue(classifier.isTransactional(firm, "[20137862] Phase 1 account details"))
        assertFalse(classifier.isTransactional(firm, "Last Chance - Sale Ends in a Few Hours"))
    }

    // ---------------------------------------------------------------------------------------
    // Payouts vs advertising. These subjects were taken from the trader's own mailbox: firms
    // use the same domain for receipts and for marketing, so the subject has to decide.
    // ---------------------------------------------------------------------------------------

    @Test
    fun `settlement wording without an amount and structural proof is not a payout`() {
        val claims = listOf(
            "\$51,548 Payout Has Been Sent",
            "Your Futures Payout Has Been Sent",
            "\$6,761,315.00 Payout Has Been Sent",
            "Payout Completed",
            "Your payout has been sent"
        )

        claims.forEach { subject ->
            val result = classifier.classify(
                mail(
                    sender = "FTMO <no-reply@ftmo.com>",
                    subject = subject,
                    body = "Your payout has been sent."
                )
            )
            assertTrue("subject: $subject", result?.kind != PropFirmEventKind.PAYOUT)
            assertNull("subject: $subject", result?.paymentKind)
        }
    }

    @Test
    fun `a sent phrase without an anchored amount and transaction proof is review only`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Payout Update",
                body = "Your payout has been sent."
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, result?.emailClassification)
    }

    @Test
    fun `approval-only payout notices remain unconfirmed for other firms`() {
        val approvals = listOf(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "\$51,548 Payout Approved",
                body = "Your payout has been approved."
            ),
            mail(
                sender = "E8 Markets <support@e8markets.com>",
                subject = "Payout Approved",
                body = "Your payout has been approved."
            )
        )

        approvals.forEach { message ->
            val result = classifier.classify(message)
            assertEquals("subject: ${message.subject}", PropFirmEventKind.OTHER, result?.kind)
            assertNull("subject: ${message.subject}", result?.paymentKind)
            assertNull("subject: ${message.subject}", result?.amountUsd)
        }

        assertNull(classifier.classify(approvals.first())?.announcedPayoutUsd)
        assertNull(classifier.classify(approvals.last())?.announcedPayoutUsd)
    }

    @Test
    fun `payout advertising is never counted as income`() {
        val adverts = listOf(
            "Top 5 Payouts of the Week + 30% Off Inside!",
            "Top Payouts of the Week. Your Name Could Be Next.",
            "Top 5 Payouts + 30% OFF All Accounts!",
            "Top 5 Payouts of May + June Offers Inside",
            "\$3,244,807 Paid Out",
            "\$3.3M+ Rewarded Last Week from FundedNext CFDs and Futures.",
            "\$3,000,000+ Paid Out This Year. Why E8 One Is Leading.",
            "One payout, huge impact",
            "This week's payout hall of fame",
            "The secret recipe for payouts",
            "What happens after your payout?",
            "From doubt to payout",
            "The Only Thing Standing Between You and Your Payout...",
            "Your first payout, on demand",
            "Weekly Competition Closing Soon & Payouts"
        )

        adverts.forEach { subject ->
            val result = classifier.classify(
                mail(
                    sender = "Instant Funding <news@instantfunding.com>",
                    subject = subject,
                    body = "Trade with us and get paid."
                )
            )
            assertTrue(
                "subject must not be a payout: $subject",
                result == null || result.kind != PropFirmEventKind.PAYOUT
            )
            assertNull("subject must not create a payout row: $subject", result?.paymentKind)
        }
    }

    @Test
    fun `someone else's payout is not income`() {
        listOf(
            "His first payout in 4 years came after he broke the rules",
            "My Last Prop Firm Payout... And What's Next",
            "We paid our first trader. What's stopping you?"
        ).forEach { subject ->
            val result = classifier.classify(
                mail(sender = "Ment Funding <team@mentfunding.com>", subject = subject)
            )
            assertEquals("third-party payout must stay excluded: $subject", PropFirmEventKind.AD, result?.kind)
            assertNull("third-party payout must not create a payment: $subject", result?.paymentKind)
        }
    }

    @Test
    fun `a cumulative payout total is not a single transfer`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Funded <Info@alphatraderfutures.com>",
                subject = "Your \$482,490 In Payouts",
                body = "Your Alpha Futures account update."
            )
        )
        assertNull(result?.paymentKind)
    }

    @Test
    fun `mail the mailbox filed as spam is dropped`() {
        assertTrue(classifier.isSpamTagged("Inbox,Spam,Category Promotions"))
        assertTrue(classifier.isSpamTagged("SPAM"))
        assertFalse(classifier.isSpamTagged("Inbox,Category Personal"))
        assertFalse(classifier.isSpamTagged(""))

        val spam = PropFirmMailInput(
            sourceEmailKey = "spam-1",
            senderEmail = "info@alphatraderfutures.com",
            senderName = "Alpha Funded",
            subject = "Your \$6,761,315.00 Payout Approved",
            body = "Your Alpha Futures account update.",
            occurredAt = 1_700_000_000_000L,
            gmailLabels = "Inbox,Spam,Category Updates"
        )
        val result = classifier.classify(spam)
        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.paymentKind)
    }

    @Test
    fun `mail filed under Promotions stays in the excluded marketing view`() {
        assertTrue(classifier.isPromotionsTagged("Inbox,Category Promotions"))
        assertFalse(classifier.isPromotionsTagged("Inbox,Category Personal"))

        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your \$51,548 Payout Has Been Sent",
                body = "Your payout has been sent.",
                gmailLabels = "Inbox,Category Promotions"
            )
        )

        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.paymentKind)
        assertNull(result?.announcedPayoutUsd)
    }

    @Test
    fun `a marketing only firm still shows up as an ad, with no account`() {
        // Equity Edge's real mail: nothing but campaign blasts from both its domains.
        listOf("hello@equityedge.co.uk", "hello@equityedge.io").forEach { sender ->
            val result = classifier.classify(
                mail(
                    sender = "Equity Edge <$sender>",
                    subject = "Top 5 Payouts + Offers Inside!",
                    body = "Our biggest giveaway ever."
                )
            )
            assertEquals("EQUITY_EDGE", result?.firmCode)
            assertEquals(PropFirmEventKind.AD, result?.kind)
            assertNull(result?.paymentKind)
        }
    }

    @Test
    fun `an announced payout is kept as unconfirmed and is not an event amount`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your Withdrawal Of \$482,490 Is Pending",
                body = "Your withdrawal request is being reviewed."
            )
        )
        // The email states a figure; it does not confirm a transfer.
        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(482_490.0, result?.announcedPayoutUsd ?: 0.0, 0.01)
        assertNull(result?.amountUsd)
    }

    @Test
    fun `a structurally verified payout is not also reported as announced`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your payout of \$51,548 was sent",
                body = "Transaction ID: TXN-AB12345"
            )
        )
        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        assertEquals(PropFirmEmailClassification.REAL_PAYOUT, result?.emailClassification)
        assertNull(result?.announcedPayoutUsd)
    }

    @Test
    fun `equity edge mail is recognised from both of its domains`() {
        val registry = com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
        assertEquals(
            "EQUITY_EDGE",
            registry.fromSenderEmail("hello@equityedge.co.uk")?.code
        )
        assertEquals(
            "EQUITY_EDGE",
            registry.fromSenderEmail("support@equityedge.io")?.code
        )
        assertEquals(
            com.gebetabirr.ethiopia.R.string.prop_firm_name_equity_edge,
            registry.fromCode("EQUITY_EDGE")?.displayNameResId
        )
    }

    @Test
    fun `approved prop firm logos resolve by id and sender while other firms use monograms`() {
        val registry = com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
        val approvedLogos = mapOf(
            "FUNDINGPIPS" to com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_fundingpips,
            "EQUITY_EDGE" to com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_equity_edge,
            "E8_MARKETS" to com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_e8_markets,
            "FUNDEDNEXT" to com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_fundednext,
            "MENT_FUNDING" to com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_ment_funding
        )

        approvedLogos.forEach { (code, logoResId) ->
            assertEquals(logoResId, registry.logoResIdForFirmId(code.lowercase()))
        }
        assertEquals(
            com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_fundednext,
            registry.logoResIdForSenderDomain("mail.FUNDEDNEXT.com")
        )
        assertEquals(
            com.gebetabirr.ethiopia.R.drawable.ic_logo_prop_fundednext,
            registry.logoResIdForSenderEmail("support@fundednext.com")
        )
        assertEquals(
            approvedLogos.keys,
            registry.all().filter { it.logoResId != null }.map { it.code }.toSet()
        )
        assertNull(registry.logoResIdForFirmId("FTMO"))
        assertNull(registry.logoResIdForFirmId("FUNDINGPIPS_ULTRA"))
        assertNull(registry.logoResIdForFirmId("not-a-registered-firm"))
        assertNull(registry.logoResIdForSenderDomain("unknown.example"))
        assertEquals(
            com.gebetabirr.ethiopia.R.string.prop_firm_unknown_name,
            registry.displayNameResId("unregistered")
        )
    }

    @Test
    fun `alpha trader and alpha funded domains remain distinct`() {
        val registry = com.gebetabirr.ethiopia.data.registry.PropFirmRegistry

        assertEquals("ALPHA_TRADER", registry.fromSenderEmail("mail@alphatraderfutures.com")?.code)
        assertEquals("ALPHA_FUNDED", registry.fromSenderEmail("mail@alphafunded.com")?.code)
    }

    @Test
    fun `FundingPips Ultra and Funded Pips retain separate registry entries`() {
        val registry = com.gebetabirr.ethiopia.data.registry.PropFirmRegistry

        assertEquals("FUNDINGPIPS", registry.fromSenderEmail("mail@fundingpips.com")?.code)
        assertEquals("FUNDINGPIPS_ULTRA", registry.fromSenderEmail("mail@fundingpipsultra.com")?.code)
        assertEquals("FUNDED_PIPS", registry.fromSenderEmail("mail@fundedpips.com")?.code)
    }

    @Test
    fun `payout advertising is an ad, not a generic event`() {
        listOf(
            "Top Payouts of the Week. Your Name Could Be Next.",
            "What happens after your payout?",
            "Top 5 Payouts of the Week + 30% Off Inside!"
        ).forEach { subject ->
            val result = classifier.classify(
                mail(sender = "Equity Edge <hello@equityedge.co.uk>", subject = subject)
            )
            assertEquals("must be an ad: $subject", PropFirmEventKind.AD, result?.kind)
            assertNull("must not be money: $subject", result?.paymentKind)
        }
    }

    @Test
    fun `credential mail stays transactional and is not an ad`() {
        listOf(
            "Important: Your \$2,000,000 Account Password",
            "Your ELITE Account Password",
            "Your Mission #003 Account",
            "Your account credentials are ready"
        ).forEach { subject ->
            val result = classifier.classify(
                mail(
                    sender = "Alpha Funded <Info@alphatraderfutures.com>",
                    subject = subject,
                    body = "Here are your credentials."
                )
            )
            assertTrue(
                "must not be an ad: $subject",
                result != null && result.kind != PropFirmEventKind.AD
            )
        }
    }

    // ------------------------------------------------------- receipt PDF attachments

    /** Verbatim text of a real FundingPips `receipt.pdf` (discount included). */
    private val fundingPipsReceipt = """
        Receipt
        Payment Identifier f69a17a247a94ca499eeb5242eb91890
        Order Date June 15, 2026
        Payment Provider Paymaxis
        Payment Method Crypto
        Adem E
        Addis Ababa, Kotebe, Addis Ababa
        Ethiopia, 1000
        ademesmael313@gmail.com
        Description Amount
        5K Two Step Phase 1 $36.00
        GOAL20 Discount Code -$6.97
        Subtotal $29.03
        Tax Rate 0%
        Total Amount $29.03
    """.trimIndent()

    @Test
    fun `order confirmation with a receipt pdf gets its price from the attachment`() {
        val result = classifier.classify(
            mail(
                subject = "Order confirmation",
                // The body really does not mention a price; only the PDF does.
                body = "Hi Adem! Thank you for your recent purchase of a challenge at FundingPips. " +
                    "We are pleased to confirm the receipt of your payment.",
                receiptText = fundingPipsReceipt
            )
        )

        assertEquals(PropFirmEventKind.PURCHASE, result?.kind)
        assertEquals(PropFirmPaymentKind.PURCHASE, result?.paymentKind)
        // The total paid after the discount, not the $36.00 list price and not the $6.97 discount.
        assertEquals(29.03, result?.amountUsd ?: 0.0, 0.001)
        assertEquals(5_000.0, result?.accountSizeUsd ?: 0.0, 0.01)
        assertEquals("Two Step", result?.program)
    }

    @Test
    fun `order confirmation without complete proof stays review only`() {
        val result = classifier.classify(
            mail(
                subject = "Order confirmation",
                body = "Thank you for your recent purchase of a challenge at FundingPips."
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, result?.emailClassification)
        assertNull(result?.amountUsd)
    }

    @Test
    fun `an unreadable receipt does not become a purchase`() {
        val result = classifier.classify(
            mail(
                subject = "Order confirmation",
                body = "Thank you for your recent purchase of a challenge.",
                receiptText = ""
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
        assertNull(result?.paymentKind)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, result?.emailClassification)
        assertNull(result?.amountUsd)
    }

    @Test
    fun `a payout amount never comes from an unrelated purchase receipt`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your payout of \$51,548 was sent",
                body = "Transaction ID: TXN-AB12345.",
                receiptText = fundingPipsReceipt
            )
        )

        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        // The receipt's $29.03 belongs to a purchase, not to income.
        assertEquals(51_548.0, result?.amountUsd ?: 0.0, 0.01)
    }

    @Test
    fun `a marketing mail with a receipt attached stays an ad with no amount`() {
        val result = classifier.classify(
            mail(
                subject = "\$47.5K. One trader. One week. 20% off",
                body = "Black Friday: 20% off all challenges.",
                receiptText = fundingPipsReceipt
            )
        )

        assertEquals(PropFirmEventKind.AD, result?.kind)
        assertNull(result?.amountUsd)
    }
}
