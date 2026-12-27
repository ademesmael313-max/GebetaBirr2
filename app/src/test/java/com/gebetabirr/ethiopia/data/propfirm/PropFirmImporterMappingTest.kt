package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PropFirmImporterMappingTest {

    private val classifier = PropFirmEmailClassifier()

    @Test
    fun `verified financial classification and reason tags survive entity mapping`() {
        val classified = classifier.classify(
            mail(
                subject = "Your payout of \$720.00 was sent",
                body = "Transaction ID: TXN-AB12345."
            )
        ) ?: error("expected a classified payout")

        val event = classified.toEventEntity()
        val payment = classified.toPaymentEntityOrNull()

        assertEquals(PropFirmEmailClassification.REAL_PAYOUT.name, event.emailClassification)
        assertEquals(0.99f, event.confidence, 0.001f)
        assertTrue(event.reasonTags.contains("STRUCTURAL_PAYOUT_OR_TRANSACTION_ID"))
        assertFalse(event.requiresReview)
        assertEquals(PropFirmEmailClassification.REAL_PAYOUT.name, payment?.emailClassification)
        assertEquals(event.reasonTags, payment?.reasonTags)
        assertFalse(payment?.amountUnconfirmed ?: true)
    }

    @Test
    fun `settled payment mapping rejects a record still marked for review`() {
        val classified = classifier.classify(
            mail(
                subject = "Your payout of \\$720.00 was sent",
                body = "Transaction ID: TXN-AB12345."
            )
        ) ?: error("expected a classified payout")

        assertNull(classified.copy(requiresReview = true).toPaymentEntityOrNull())
    }

    @Test
    fun `personal pending request without amount maps to a visible unconfirmed payout row`() {
        val classified = classifier.classify(
            mail(
                subject = "Your Withdrawal Is Pending",
                body = "Your withdrawal request is being reviewed."
            )
        ) ?: error("expected a classified pending request")

        val event = classified.toEventEntity()
        val payment = classified.toPaymentEntityOrNull()

        assertEquals(PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING.name, event.emailClassification)
        assertEquals("PAYOUT_REQUESTED_OR_PENDING", payment?.emailClassification)
        assertEquals(PropFirmPaymentKind.PAYOUT.name, payment?.kind)
        assertTrue(payment?.amountUnconfirmed == true)
        assertNull(payment?.amountUsd)
        assertEquals(0.72f, payment?.confidence ?: -1f, 0.001f)
    }

    @Test
    fun `review candidate amount alone does not produce a payment row`() {
        val classified = classifier.classify(
            mail(
                subject = "Order confirmation",
                body = "Amount: \$520.00."
            )
        ) ?: error("expected a review event")

        assertNotNull(classified.amountUsd)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW, classified.emailClassification)
        assertNull(classified.toPaymentEntityOrNull())
    }

    private fun mail(subject: String, body: String) = PropFirmMailInput(
        sourceEmailKey = "mapping-test|$subject",
        senderEmail = "no-reply@ftmo.com",
        senderName = "FTMO",
        subject = subject,
        body = body,
        occurredAt = 1_700_000_000_000L
    )
}
