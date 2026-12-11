package com.gebetabirr.ethiopia.data.propfirm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Receipts in this file are the literal text of real FundingPips `receipt.pdf` attachments
 * (whitespace normalised). Two of them carry a discount line, which is the case that matters:
 * the list price is $36.00, the discount is -$6.97, and only the $29.03 total is money spent.
 */
class PropFirmReceiptParserTest {

    private val discountedReceipt = """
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

    private val studentReceipt = """
        Receipt
        Payment Identifier b72b62aecc2c456da0a8dd86c9b0129c
        Order Date May 14, 2026
        Payment Provider Paymaxis
        Payment Method Crypto
        Adem E
        Addis Ababa, Kotebe, Addis Ababa
        Ethiopia, 1000
        ademesmael313@gmail.com
        Description Amount
        5K Two Step Student $36.00
        FP Discount Code -$6.97
        Subtotal $29.03
        Tax Rate 0%
        Total Amount $29.03
    """.trimIndent()

    private val plainReceipt = """
        Receipt
        FP Purchase Order f23bd458-15fc-48c1-b638-a354a7ebda16
        Order Date September 04, 2024
        Payment Provider Paymaxis
        Payment Method Qr
        Adem E
        Addis Ababa, Kotebe, Addis Ababa
        Ethiopia, 1000
        ademesmael313@gmail.com
        Description Amount
        10K Two Step Student $66.00
        Subtotal $66.00
        Tax Rate 0%
        Total Amount $66.00
    """.trimIndent()

    @Test
    fun `discounted receipt reports the total paid, not the list price`() {
        val details = PropFirmReceiptParser.parse(discountedReceipt)

        assertNotNull(details)
        assertEquals(29.03, details!!.totalUsd ?: 0.0, 0.001)
        // $36.00 is the list price and -$6.97 is the discount; neither is money spent.
        assertFalse(details.totalUsd!! == 36.0)
        assertFalse(details.totalUsd!!.let { Math.abs(it - 6.97) < 0.001 })
    }

    @Test
    fun `receipt without a discount reports its total`() {
        val details = PropFirmReceiptParser.parse(plainReceipt)

        assertEquals(66.00, details!!.totalUsd ?: 0.0, 0.001)
    }

    @Test
    fun `account size and description come from the line item`() {
        val details = PropFirmReceiptParser.parse(discountedReceipt)!!

        assertEquals(5_000.0, details.accountSizeUsd ?: 0.0, 0.01)
        assertEquals("5K Two Step Phase 1", details.description)
        assertEquals("Two Step", details.program)
        assertTrue(details.hasAmount)
    }

    @Test
    fun `a ten K receipt is a ten thousand account`() {
        val details = PropFirmReceiptParser.parse(plainReceipt)!!

        assertEquals(10_000.0, details.accountSizeUsd ?: 0.0, 0.01)
    }

    @Test
    fun `order date is read from the receipt`() {
        val details = PropFirmReceiptParser.parse(discountedReceipt)!!

        val formatted = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(details.orderDateMs!!)
        assertEquals("2026-06-15", formatted)

        // A two-digit day still parses ("September 04, 2024").
        val plain = PropFirmReceiptParser.parse(plainReceipt)!!
        val plainDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(plain.orderDateMs!!)
        assertEquals("2024-09-04", plainDate)
    }

    @Test
    fun `student and practitioner receipts both resolve`() {
        assertEquals("Two Step", PropFirmReceiptParser.parse(studentReceipt)!!.program)
        assertEquals(29.03, PropFirmReceiptParser.parse(studentReceipt)!!.totalUsd ?: 0.0, 0.001)
    }

    @Test
    fun `subtotal alone is never mistaken for the total`() {
        val subtotalOnly = """
            Description Amount
            5K Two Step Student $36.00
            Discount Code -$6.97
            Subtotal $29.03
            Tax Rate 0%
        """.trimIndent()

        // No "Total Amount" line, so there is no total to report. Guessing one would be inventing
        // a price the receipt did not state.
        assertNull(PropFirmReceiptParser.findTotal(subtotalOnly))
    }

    @Test
    fun `a receipt with no text yields nothing`() {
        assertNull(PropFirmReceiptParser.parse(null))
        assertNull(PropFirmReceiptParser.parse(""))
        assertNull(PropFirmReceiptParser.parse("   \n  \n"))

        val noTotal = PropFirmReceiptParser.parse("Receipt\nPayment Provider Paymaxis\nAdem E")
        assertNull(noTotal?.totalUsd)
        assertFalse(noTotal?.hasAmount ?: false)
    }

    @Test
    fun `receipt identifier is captured`() {
        assertEquals(
            "f69a17a247a94ca499eeb5242eb91890",
            PropFirmReceiptParser.parse(discountedReceipt)!!.receiptId
        )
    }

    // ------------------------------------------------------------ PDF text extraction

    @Test
    fun `pdf text extractor rejects binary noise as unreadable`() {
        // An image-only scan has no text layer. Nothing readable may come back from it.
        val noise = String(ByteArray(600) { (it * 7 % 255).toByte() }, Charsets.ISO_8859_1)

        assertFalse(PdfTextExtractor.looksReadable(noise))
        assertNull(PdfTextExtractor.extractText(noise.toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun `pdf text extractor accepts plain text`() {
        assertTrue(PdfTextExtractor.looksReadable(discountedReceipt))
    }
}
