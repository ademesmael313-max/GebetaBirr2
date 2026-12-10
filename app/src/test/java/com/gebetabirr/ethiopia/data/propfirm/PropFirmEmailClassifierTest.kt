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
        date: Long = 1_700_000_000_000L
    ) = PropFirmMailInput(
        sourceEmailKey = "test|$subject",
        senderEmail = sender.substringAfter('<').substringBefore('>'),
        senderName = sender.substringBefore('<').trim(),
        subject = subject,
        body = body,
        occurredAt = date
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
    fun `payout subject with amount yields a payout of that amount`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Funded <Info@alphatraderfutures.com>",
                subject = "\$51,548 Payout Approved",
                body = "Your payout has been approved."
            )
        )

        assertEquals(PropFirmEventKind.PAYOUT, result?.kind)
        assertEquals(PropFirmPaymentKind.PAYOUT, result?.paymentKind)
        assertEquals(51_548.0, result?.amountUsd ?: 0.0, 0.01)
        assertEquals("ALPHA_TRADER", result?.firmCode)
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
    fun `marketing mail from a prop firm is rejected`() {
        val result = classifier.classify(
            mail(
                subject = "\$47.5K. One trader. One week. 20% off 🎄",
                body = "Black Friday: 20% off all challenges."
            )
        )

        assertNull(result)
    }

    @Test
    fun `free account giveaway is rejected`() {
        val result = classifier.classify(
            mail(
                sender = "Alpha Trader Firm <Info@alphatraderfutures.com>",
                subject = "Claim Your 5th Free Account",
                body = "Grab your free account before midnight."
            )
        )

        assertNull(result)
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
}
