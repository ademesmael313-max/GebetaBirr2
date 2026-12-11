package com.gebetabirr.ethiopia.data.propfirm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

/**
 * Round-trips a real, compressed PDF through [PdfTextExtractor].
 *
 * The fixture is built here rather than committed as a binary so the exact structure matters:
 * a `FlateDecode` content stream that draws a receipt the way Stripe/Paymaxis templates do -
 * `BT`, text, `Td` between lines, `TJ` arrays and `Tj` operators - and then the parser is asked to
 * read the price out of it.
 */
class PdfTextExtractorTest {

    /** Builds a one-page PDF whose content stream is zlib-compressed, like a real receipt. */
    private fun pdfWith(content: String): ByteArray {
        val compressed = deflate(content.toByteArray(Charsets.ISO_8859_1))
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(Charsets.ISO_8859_1))
        out.write("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        out.write("2 0 obj\n<< /Type /Pages >>\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        out.write(
            ("3 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n")
                .toByteArray(Charsets.ISO_8859_1)
        )
        out.write(compressed)
        out.write("\nendstream\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        out.write("%%EOF\n".toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream(raw.size * 2)
        val buffer = ByteArray(8192)
        while (!deflater.finished()) {
            val read = deflater.deflate(buffer)
            out.write(buffer, 0, read)
        }
        deflater.end()
        return out.toByteArray()
    }

    @Test
    fun `compressed receipt stream is read and priced`() {
        // Every line with its own Td, an escaped paren, and a two-element TJ array.
        val content = """
            BT
            /F1 12 Tf
            40 800 Td
            (Receipt) Tj
            0 -18 Td
            (Order Date June 15, 2026) Tj
            0 -18 Td
            (5K Two Step Phase 1) Tj
            0 -18 Td
            (GOAL20 Discount Code -${'$'}6.97) Tj
            0 -18 Td
            (Subtotal ${'$'}29.03) Tj
            0 -18 Td
            [(Total Amount ) -250 (${'$'}29.03)] TJ
            ET
        """.trimIndent()

        val text = PdfTextExtractor.extractText(pdfWith(content))

        assertTrue("expected readable text, got: $text", PdfTextExtractor.looksReadable(text ?: ""))
        assertTrue(text!!.contains("Total Amount"))

        val details = PropFirmReceiptParser.parse(text)
        // The compressed stream survives, and the discounted total is still what comes out.
        assertEquals(29.03, details?.totalUsd ?: 0.0, 0.001)
    }

    @Test
    fun `escaped parens and octal dashes are decoded`() {
        val content = """
            BT
            40 800 Td
            (Receipt \050copy\051) Tj
            0 -18 Td
            (Total Amount ${'$'}66.00) Tj
            ET
        """.trimIndent()

        val text = PdfTextExtractor.extractText(pdfWith(content))

        assertTrue("got: $text", text!!.contains("Receipt (copy)"))
        assertEquals(66.00, PropFirmReceiptParser.parse(text)?.totalUsd ?: 0.0, 0.001)
    }

    @Test
    fun `a pdf with no readable stream returns null`() {
        val junk = "%PDF-1.4\n1 0 obj\n<< /Type /Font >>\nendobj\n%%EOF\n".toByteArray(Charsets.ISO_8859_1)

        assertNull(PdfTextExtractor.extractText(junk))
    }
}
