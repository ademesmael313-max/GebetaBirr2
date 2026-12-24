package com.gebetabirr.ethiopia.data.propfirm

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
        gmailLabels: String = ""
    ) = PropFirmMailInput(
        sourceEmailKey = "test|$subject",
        senderEmail = sender.substringAfter('<').substringBefore('>'),
        senderName = sender.substringBefore('<').trim(),
        subject = subject,
        body = body,
        occurredAt = date,
        receiptText = receiptText,
        gmailLabels = gmailLabels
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
    fun `order confirmation counts as a purchase`() {
        val result = classifier.classify(
            mail(subject = "Order confirmation", body = "Thank you for your recent purchase of a challenge.")
        )

        assertEquals(PropFirmEventKind.PURCHASE, result?.kind)
        assertEquals(PropFirmPaymentKind.PURCHASE, result?.paymentKind)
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
    fun `payout subject with amount and transfer evidence yields a payout`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your \$51,548 Payout Has Been Sent",
                body = "Your payout has been sent."
            )
        )

        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
        assertEquals(51_548.0, result?.amountUsd ?: 0.0, 0.01)
        assertEquals("FTMO", result?.firmCode)
    }

    @Test
    fun `Alpha Trader notices never create purchase or payout records`() {
        val messages = listOf(
            mail(
                sender = "Alpha Funded <Info@alphatraderfutures.com>",
                subject = "\$51,548 Payout Approved",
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
                body = "Thank you for your purchase.",
                receiptText = fundingPipsReceipt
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
            assertEquals("subject: ${message.subject}", PropFirmEventKind.OTHER, result?.kind)
            assertNull("subject: ${message.subject}", result?.paymentKind)
            assertNull("subject: ${message.subject}", result?.amountUsd)
            assertNull("subject: ${message.subject}", result?.announcedPayoutUsd)
        }
    }

    @Test
    fun `pending withdrawal is not counted as a received payout`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Trader Firm <send@alphatraderfirm.com>",
                subject = "Your Withdrawal Is Pending",
                body = "Your withdrawal request is being reviewed."
            )
        )

        assertEquals(PropFirmEventKind.OTHER, result?.kind)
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
    fun `payout receipts with transfer evidence are counted as payouts`() {
        val receipts = listOf(
            "\$51,548 Payout Has Been Sent",
            "Your Futures Payout Has Been Sent",
            "Your \$6,761,315.00 Payout Has Been Sent",
            "Payout Completed",
            "Your payout has been sent"
        )

        receipts.forEach { subject ->
            val result = classifier.classify(
                mail(
                    sender = "FTMO <no-reply@ftmo.com>",
                    subject = subject,
                    body = "Your account update."
                )
            )
            assertEquals("subject: $subject", PropFirmEventKind.PAYOUT, result?.kind)
            assertEquals("subject: $subject", PropFirmPaymentKind.PAYOUT, result?.paymentKind)
            assertNull("subject: $subject", result?.announcedPayoutUsd)
        }
    }

    @Test
    fun `payout body confirms a transfer when it says the funds were sent`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Payout Update",
                body = "Your payout has been sent."
            )
        )

        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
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

        assertEquals(51_548.0, classifier.classify(approvals.first())?.announcedPayoutUsd ?: 0.0, 0.01)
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
    fun `a confirmed payout is not also reported as announced`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your \$51,548 Payout Has Been Sent"
            )
        )
        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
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
    fun `order confirmation without an attachment still records no amount`() {
        val result = classifier.classify(
            mail(
                subject = "Order confirmation",
                body = "Thank you for your recent purchase of a challenge at FundingPips."
            )
        )

        assertEquals(PropFirmEventKind.PURCHASE, result?.kind)
        // Nothing is invented when the price is nowhere to be found.
        assertNull(result?.amountUsd)
    }

    @Test
    fun `an unreadable receipt leaves the purchase unpriced instead of guessing`() {
        val result = classifier.classify(
            mail(
                subject = "Order confirmation",
                body = "Thank you for your recent purchase of a challenge.",
                receiptText = ""
            )
        )

        assertEquals(PropFirmEventKind.PURCHASE, result?.kind)
        assertNull(result?.amountUsd)
    }

    @Test
    fun `a payout mail never takes its figure from a receipt`() {
        val result = classifier.classify(
            mail(
                sender = "FTMO <no-reply@ftmo.com>",
                subject = "Your \$51,548 Payout Has Been Sent",
                body = "Your payout has been sent.",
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
