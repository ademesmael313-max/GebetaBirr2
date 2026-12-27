package com.gebetabirr.ethiopia.data.local.dao

import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentSource
import org.junit.Assert.assertEquals
import org.junit.Test

class PropFirmDaoReplacementTest {

    @Test
    fun `reimport preserves a manual amount on a still verified purchase`() {
        val previous = payment(amount = 119.0, source = PropFirmPaymentSource.MANUAL)
        val replacement = payment(amount = 122.57, source = PropFirmPaymentSource.RECEIPT)

        val result = preserveManualPurchaseAmount(previous, replacement)

        assertEquals(119.0, result.amountUsd ?: 0.0, 0.001)
        assertEquals(PropFirmPaymentSource.MANUAL, result.amountSource)
    }

    @Test
    fun `reimport preserves a user-cleared amount on a still verified purchase`() {
        val previous = payment(amount = null, source = PropFirmPaymentSource.MANUAL)
        val replacement = payment(amount = 122.57, source = PropFirmPaymentSource.RECEIPT)

        val result = preserveManualPurchaseAmount(previous, replacement)

        assertEquals(null, result.amountUsd)
        assertEquals(PropFirmPaymentSource.MANUAL, result.amountSource)
    }

    @Test
    fun `legacy manual amount is retained only after the imported purchase is verified`() {
        val previous = payment(
            amount = 119.0,
            source = PropFirmPaymentSource.MANUAL,
            classification = PropFirmEmailClassification.UNKNOWN_REVIEW.name,
            confidence = 0f
        )
        val replacement = payment(amount = 122.57, source = PropFirmPaymentSource.RECEIPT)

        val result = preserveManualPurchaseAmount(previous, replacement)

        assertEquals(119.0, result.amountUsd ?: 0.0, 0.001)
        assertEquals(PropFirmPaymentSource.MANUAL, result.amountSource)
    }

    @Test
    fun `manual amount is not carried over if the replacement no longer qualifies`() {
        val previous = payment(amount = 119.0, source = PropFirmPaymentSource.MANUAL)
        val replacement = payment(
            amount = null,
            source = null,
            classification = PropFirmEmailClassification.UNKNOWN_REVIEW.name,
            confidence = 0f
        )

        val result = preserveManualPurchaseAmount(previous, replacement)

        assertEquals(null, result.amountUsd)
        assertEquals(null, result.amountSource)
        assertEquals(PropFirmEmailClassification.UNKNOWN_REVIEW.name, result.emailClassification)
    }

    private fun payment(
        amount: Double?,
        source: String?,
        classification: String = PropFirmEmailClassification.PURCHASE_OR_FEE.name,
        confidence: Float = 0.99f,
        kind: String = PropFirmPaymentKind.PURCHASE.name
    ) = PropFirmPaymentEntity(
        firmCode = "FUNDEDNEXT",
        accountRef = null,
        kind = kind,
        amountUsd = amount,
        occurredAt = 1_700_000_000_000L,
        description = "Purchase",
        sourceSubject = "Order confirmation",
        sourceEmailKey = "message-id-1",
        amountSource = source,
        emailClassification = classification,
        confidence = confidence
    )
}
