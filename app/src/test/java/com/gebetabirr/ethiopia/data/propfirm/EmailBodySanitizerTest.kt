package com.gebetabirr.ethiopia.data.propfirm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailBodySanitizerTest {

    @Test
    fun `marketing signals keep visible unsubscribe footers but discard quoted replies`() {
        val body = """
            Current message with payout information.

            Unsubscribe from this newsletter.
            On Tue, 10 Dec 2026 at 10:00, Support wrote:
            Previous campaign coupon code SAVE20.
        """.trimIndent()

        val signals = EmailBodySanitizer.forMarketingSignals(body)
        val evidence = EmailBodySanitizer.forAmountExtraction(body)

        assertTrue(signals.contains("Unsubscribe"))
        assertFalse(signals.contains("SAVE20"))
        assertFalse(evidence.contains("Unsubscribe"))
        assertFalse(evidence.contains("SAVE20"))
    }

    @Test
    fun `hidden html content is removed before signal or evidence extraction`() {
        val body = """
            <div>Visible transaction notice.</div>
            <div style="display:none">Transaction ID: TXN-AB12345.</div>
        """.trimIndent()

        assertFalse(EmailBodySanitizer.forSignals(body).contains("TXN-AB12345"))
        assertFalse(EmailBodySanitizer.forAmountExtraction(body).contains("TXN-AB12345"))
    }
}
