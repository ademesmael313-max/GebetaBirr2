package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Calendar

/** Lightweight, local-only parser for the confirmation draft produced by on-device speech recognition. */
data class VoiceEntryDraft(
    val amount: Double,
    val type: TransactionType,
    val description: String,
    val timestamp: Long
)

object VoiceEntryParser {
    private val amountPattern = Regex("""(?<![\d.])([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)(?![\d.])""")
    private val debitWords = listOf(
        "spent", "paid", "bought", "purchase", "debit", "withdrawn", "sent",
        "ከፈልኩ", "ከፈለ", "ወጣ", "ወጪ", "ገዛ", "ተከፈለ"
    )
    private val creditWords = listOf(
        "received", "earned", "deposited", "income", "credited", "got paid",
        "ተቀበልኩ", "ተቀበለ", "ገባ", "ገቢ", "ተቀመጠ"
    )

    fun parse(
        text: String,
        now: Long = System.currentTimeMillis(),
        fallbackDescription: String = ""
    ): VoiceEntryDraft? {
        val normalized = text.trim().lowercase()
        val amount = amountPattern.find(normalized)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toDoubleOrNull()
            ?.takeIf { it > 0.0 && it.isFinite() }
            ?: return null

        val gotPaid = normalized.contains("got paid")
        val debit = !gotPaid && debitWords.any { normalized.contains(it) }
        val credit = creditWords.any { normalized.contains(it) }
        if (debit == credit) return null
        val type = if (credit) TransactionType.CREDIT else TransactionType.DEBIT

        val cleanDescription = normalized
            .replace(amountPattern, " ")
            .replace(Regex("\\b(spent|paid|bought|purchase|debit|withdrawn|sent|received|earned|deposited|income|credited|got paid)\\b"), " ")
            .replace(Regex("\\b(yesterday|today|on|for|at|birr|etb)\\b"), " ")
            .replace(Regex("(ከፈልኩ|ከፈለ|ወጣ|ወጪ|ገዛ|ተከፈለ|ተቀበልኩ|ተቀበለ|ገባ|ገቢ|ተቀመጠ|ትላንት|ዛሬ|ብር)"), " ")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { fallbackDescription }

        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        if (normalized.contains("yesterday") || normalized.contains("ትላንት")) {
            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }
        return VoiceEntryDraft(amount, type, cleanDescription.replaceFirstChar { it.uppercase() }, calendar.timeInMillis)
    }
}
