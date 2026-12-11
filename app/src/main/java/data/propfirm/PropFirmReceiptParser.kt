package com.gebetabirr.ethiopia.data.propfirm

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * What a purchase receipt states, read from the PDF attached to the firm's order-confirmation
 * email rather than from the email body.
 *
 * FundingPips is the motivating case: its order-confirmation body says only "we are pleased to
 * confirm the receipt of your payment" and puts the price exclusively in `receipt.pdf`. The email
 * therefore could never give the app an amount, and every FundingPips purchase sat at "amount not
 * stated" even though the user had the exact figure in the attachment.
 *
 * Only figures the receipt names explicitly are returned. In particular the **discount line is
 * not the price**: a real FundingPips receipt reads
 *
 * ```
 * 5K Two Step Phase 1      $36.00
 * GOAL20 Discount Code     -$6.97
 * Subtotal                 $29.03
 * Total Amount             $29.03
 * ```
 *
 * The money that left the user's account is the total ($29.03), not the list price ($36.00) and
 * not the discount ($6.97). A receipt that states no total yields no amount at all.
 */
data class PropFirmReceiptDetails(
    /** What the trader actually paid, after any discount. Null when the receipt does not say. */
    val totalUsd: Double?,
    /** Order date printed on the receipt, when present and parseable. */
    val orderDateMs: Long?,
    /** Account size named by the line item, e.g. `5K` in "5K Two Step Student" -> 5000. */
    val accountSizeUsd: Double?,
    /** Line item text without its amount, e.g. "5K Two Step Phase 1". */
    val description: String?,
    /** Program family named by the line item, e.g. "Two Step". */
    val program: String?,
    /** Firm-side identifier for the receipt (payment id / purchase order). */
    val receiptId: String?
) {
    /** True when the receipt gave us enough to attach a price to the payment. */
    val hasAmount: Boolean get() = totalUsd != null && totalUsd > 0.0
}

/**
 * Reads the money facts out of a PDF receipt's extracted text.
 *
 * Kept free of Android and PDF-library types so it is unit-testable on the JVM.
 */
object PropFirmReceiptParser {

    fun parse(receiptText: String?): PropFirmReceiptDetails? {
        val text = receiptText?.replace("\r\n", "\n")?.replace('\r', '\n') ?: return null
        if (text.isBlank()) return null

        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val lineItem = findLineItem(lines)

        return PropFirmReceiptDetails(
            totalUsd = findTotal(text),
            orderDateMs = findOrderDate(text),
            accountSizeUsd = lineItem?.let { accountSizeOf(it) },
            description = lineItem?.let { amountAtEnd.replace(it, "").trim() }
                ?.takeIf { it.isNotEmpty() },
            program = lineItem?.let { programOf(it) },
            receiptId = findReceiptId(text)
        )
    }

    /**
     * The total actually paid. "Total Amount" is preferred; a bare "Total" is accepted only when
     * it is not part of "Subtotal". The last match wins, because receipt templates print the
     * total at the end, below the subtotal and the discount.
     */
    fun findTotal(text: String): Double? {
        TOTAL_AMOUNT.findAll(text).lastOrNull()?.let { match ->
            parseUsd(match.groupValues[1])?.let { return it }
        }
        BARE_TOTAL.findAll(text).lastOrNull()?.let { match ->
            val before = text.substring(maxOf(0, match.range.first - 3), match.range.first)
            if (!before.equals("sub", ignoreCase = true)) {
                parseUsd(match.groupValues[1])?.let { return it }
            }
        }
        return null
    }

    /** The line item being bought, e.g. "5K Two Step Student  $36.00". */
    private fun findLineItem(lines: List<String>): String? {
        // Prefer a line that names a program and carries an amount.
        lines.firstOrNull { line ->
            amountAtEnd.containsMatchIn(line) && PROGRAM_HINTS.any { line.contains(it, ignoreCase = true) }
        }?.let { return it }

        // Otherwise the first priced line after a "Description Amount" header.
        val headerIndex = lines.indexOfFirst { DESCRIPTION_HEADER.containsMatchIn(it) }
        if (headerIndex >= 0) {
            lines.drop(headerIndex + 1).firstOrNull { amountAtEnd.containsMatchIn(it) }
                ?.let { return it }
        }

        return null
    }

    private fun accountSizeOf(lineItem: String): Double? {
        SIZE_SHORTHAND.find(lineItem)?.groupValues?.getOrNull(1)?.let { raw ->
            val thousands = raw.replace(",", "").toDoubleOrNull()
            if (thousands != null && thousands > 0.0) return thousands * 1_000.0
        }
        SIZE_FULL.find(lineItem)?.groupValues?.getOrNull(1)?.let { raw ->
            parseUsd(raw)?.let { if (it >= 1_000.0) return it }
        }
        return null
    }

    private fun programOf(lineItem: String): String? =
        PROGRAM_HINTS.firstOrNull { lineItem.contains(it, ignoreCase = true) }

    private fun findOrderDate(text: String): Long? {
        ISO_DATE.find(text)?.groupValues?.getOrNull(1)?.let { iso ->
            parseDate(iso, listOf("yyyy-MM-dd"))?.let { return it }
        }
        LONG_DATE.find(text)?.groupValues?.getOrNull(1)?.let { long ->
            parseDate(long, listOf("MMMM d, yyyy", "MMM d, yyyy", "d MMMM yyyy", "d MMM yyyy"))
                ?.let { return it }
        }
        return null
    }

    private fun parseDate(raw: String, patterns: List<String>): Long? {
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(raw.trim())
            }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return null
    }

    private fun findReceiptId(text: String): String? {
        PAYMENT_IDENTIFIER.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { return it }
        PURCHASE_ORDER.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { return it }
        return null
    }

    private fun parseUsd(raw: String): Double? =
        raw.replace(",", "").replace("$", "").trim().toDoubleOrNull()

    private val TOTAL_AMOUNT = Regex(
        """total\s*amount\s*:?\s*(?:[A-Z]{3}\s*)?\$?\s*([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // A bare "Total" line. "Subtotal" is excluded by the caller's lookback check.
    private val BARE_TOTAL = Regex(
        """\btotal\s*:?\s*(?:[A-Z]{3}\s*)?\$?\s*([\d,]+(?:\.\d{1,2})?)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    private val DESCRIPTION_HEADER = Regex("""description\s+amount""", RegexOption.IGNORE_CASE)

    // Trailing money on a line item: "$36.00", "36.00 USD", "-$6.97".
    private val amountAtEnd = Regex("""-?\s*(?:[A-Z]{3}\s*)?\$?\s*[\d,]+\.\d{2}\s*(?:[A-Z]{3})?\s*$""")

    private val SIZE_SHORTHAND = Regex("""(?<![\d.])(\d{1,3}(?:\.\d)?)\s*[Kk](?![a-zA-Z])""")
    private val SIZE_FULL = Regex("""\$?\s*([\d,]{4,})""")

    private val ISO_DATE = Regex("""(?:order|purchase)?\s*date\s*:?\s*(\d{4}-\d{2}-\d{2})""", RegexOption.IGNORE_CASE)
    private val LONG_DATE = Regex(
        """(?:order|purchase)?\s*date\s*:?\s*([A-Z][a-z]+\s+\d{1,2},\s+\d{4}|\d{1,2}\s+[A-Z][a-z]+\s+\d{4})""",
        RegexOption.IGNORE_CASE
    )

    private val PAYMENT_IDENTIFIER = Regex("""payment\s+identifier\s*:?\s*([A-Za-z0-9-]{6,})""", RegexOption.IGNORE_CASE)
    private val PURCHASE_ORDER = Regex("""purchase\s+order\s*:?\s*([A-Za-z0-9-]{6,})""", RegexOption.IGNORE_CASE)

    private val PROGRAM_HINTS = listOf(
        "Two Step", "2 Step", "One Step", "1 Step", "Instant", "FLEX", "ELITE", "Pro",
        "Rapid", "Swing", "Student", "Practitioner", "Aggressive"
    )
}
