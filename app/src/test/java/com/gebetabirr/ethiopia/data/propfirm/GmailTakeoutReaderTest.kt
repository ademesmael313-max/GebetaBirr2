package com.gebetabirr.ethiopia.data.propfirm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class GmailTakeoutReaderTest {

    @Test
    fun `pdf filename is used when an export labels the attachment as application text`() {
        val receiptPdf = pdfWithText(
            "Receipt",
            "Invoice Number: INV-AB12345",
            "Payment Method: Visa",
            "Total Amount \$199.00"
        )
        val boundary = "takeout-test-boundary"
        val topHeaders = (
            "From: FundedNext <updates@fundednext.com>\r\n" +
                "Content-Type: multipart/mixed; boundary=\"$boundary\"\r\n\r\n"
            ).toByteArray(Charsets.ISO_8859_1)
        val mimeBody = (
            "--$boundary\r\n" +
                "Content-Type: application/text; name=\"receipt.pdf\"\r\n" +
                "Content-Disposition: attachment; filename=\"receipt.pdf\"\r\n" +
                "Content-Transfer-Encoding: quoted-printable\r\n\r\n" +
                encodeQuotedPrintable(receiptPdf) + "\r\n" +
                "--$boundary--\r\n"
            ).toByteArray(Charsets.ISO_8859_1)
        val message = topHeaders + mimeBody

        val receiptText = GmailTakeoutReader().extractPdfReceipt(
            bytes = message,
            headerEnd = topHeaders.size,
            headers = mapOf("content-type" to "multipart/mixed; boundary=\"$boundary\"")
        )

        assertNotNull(receiptText)
        assertTrue(receiptText!!.contains("Payment Method: Visa"))
        val classified = PropFirmEmailClassifier().classify(
            PropFirmMailInput(
                sourceEmailKey = "takeout-reader-test",
                senderEmail = "updates@fundednext.com",
                senderName = "FundedNext",
                subject = "FundedNext - New plan purchase",
                body = "Thanks for purchasing a challenge.",
                occurredAt = 1_700_000_000_000L,
                receiptText = receiptText
            )
        )
        assertEquals("PURCHASE_OR_FEE", classified?.emailClassification?.name)
        assertEquals(199.0, classified?.amountUsd ?: 0.0, 0.001)
    }

    private fun encodeQuotedPrintable(bytes: ByteArray): String {
        val hex = "0123456789ABCDEF"
        return buildString(bytes.size * 3) {
            bytes.forEach { byte ->
                val value = byte.toInt() and 0xff
                append('=')
                append(hex[value ushr 4])
                append(hex[value and 0x0f])
            }
        }
    }

    private fun pdfWithText(vararg lines: String): ByteArray {
        val content = buildString {
            append("BT\n/F1 12 Tf\n40 800 Td\n")
            lines.forEach { line ->
                val escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("(").append(escaped).append(") Tj\n0 -18 Td\n")
            }
            append("ET\n")
        }.toByteArray(Charsets.ISO_8859_1)
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        out.write("3 0 obj\n<< /Length ${content.size} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
        out.write(content)
        out.write("\nendstream\nendobj\n%%EOF\n".toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }
}
