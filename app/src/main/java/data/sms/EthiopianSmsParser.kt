package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.TransactionType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EthiopianSmsParser @Inject constructor() {

    private val balancePatterns = listOf(
        Regex(
            """(?:Current|Available|Avail\.?|New|Wallet|Your(?:\s+telebirr)?|Acct|Account)?\s*(?:Balance|Bal\.?)\s*(?:is|:|\-)?\s*(?:ETB|Birr|ብር)?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|ብር)?""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:ቀሪ\s*ሂሳብዎ|ቀሪ\s*ሂሳብ)\s*(?:ETB|Birr|ብር)?\s*([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:ብር|ETB)?""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:ETB|Birr|ብር)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)\s*(?:is your|your|balance|bal)""",
            RegexOption.IGNORE_CASE
        )
    )

    private val creditKeywords = listOf(
        "credited", "received", "deposited", "cr.", "cr ",
        "transferred to you", "inflow", "ገቢ", "deposit",
        "funded", "topped up", "top-up", "recharge", "credit transaction"
    )

    private val debitKeywords = listOf(
        "debited", "transferred", "paid", "withdrawn", "sent",
        "dr.", "dr ", "payment of", "purchase", "ወጪ",
        "withdrawal", "charged", "fee", "bought", "airtime", "debit transaction"
    )

    private val amountPatterns = listOf(
        Regex(
            """(?:ETB|Birr|ብር)\s*([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|ብር)""",
            RegexOption.IGNORE_CASE
        )
    )

    private val accountPatterns = listOf(
        // Keep visible prefixes before the stars (CBE uses 1****1234; wallets may use phones).
        Regex("""((?<!\d)(?:\d{1,15}\s*\*{2,}[0-9]{3,4}|\*{2,}[0-9]{3,4})(?!\d))"""),
        Regex("""(?:A/C|Acct|Account|acct|a/c)\s*[:.\-]?\s*\*{0,4}([0-9]{4,})""", RegexOption.IGNORE_CASE),
        Regex("""(?:ending\s+with|ending)\s+([0-9]{4})""", RegexOption.IGNORE_CASE)
    )

    private val ownAccountContext = Regex(
        """(?:your|my)\s+(?:[a-z-]+\s+)?(?:account|a/c|acct|wallet|phone(?:\s+number)?)(?:\s+(?:number|no\.?))?$""",
        RegexOption.IGNORE_CASE
    )
    private val fromAccountContext = Regex(
        """from\s+(?:(?:your|my|the)\s+)?(?:account|a/c|acct|wallet|phone(?:\s+number)?|mobile(?:\s+number)?)(?:\s+(?:number|no\.?))?$""",
        RegexOption.IGNORE_CASE
    )
    private val toAccountContext = Regex(
        """to\s+(?:(?:your|my|the)\s+)?(?:account|a/c|acct|wallet|phone(?:\s+number)?|mobile(?:\s+number)?)(?:\s+(?:number|no\.?))?$""",
        RegexOption.IGNORE_CASE
    )

    private data class AccountCandidate(
        val raw: String,
        val start: Int,
        val end: Int
    )

    fun parse(sender: String, body: String, timestamp: Long): ParsedSms? {
        val bankInfo = BankRegistry.findBySender(sender) ?: return null
        val bodyLower = body.lowercase()

        val balance = extractBalance(body)
        val txType = detectTransactionType(bodyLower)
        val txAmount = if (txType != null) extractTransactionAmount(body, balance) else null
        val accountMask = extractAccountMask(body, txType)
        val description = buildDescription(body, txType)

        if (balance == null && txAmount == null) return null

        return ParsedSms(
            bankCode = bankInfo.code,
            accountMask = accountMask,
            transactionType = txType,
            transactionAmount = txAmount,
            balance = balance,
            description = description,
            timestamp = timestamp
        )
    }

    private fun extractBalance(body: String): Double? {
        for (pattern in balancePatterns) {
            val match = pattern.find(body)
            if (match != null) {
                val raw = match.groupValues[1].replace(",", "")
                return raw.toDoubleOrNull()
            }
        }
        return null
    }

    private fun detectTransactionType(bodyLower: String): TransactionType? {
        val creditScore = creditKeywords.count { bodyLower.contains(it) }
        val debitScore = debitKeywords.count { bodyLower.contains(it) }
        return when {
            creditScore > debitScore -> TransactionType.CREDIT
            debitScore > creditScore -> TransactionType.DEBIT
            creditScore > 0 -> TransactionType.CREDIT
            debitScore > 0 -> TransactionType.DEBIT
            else -> null
        }
    }

    private fun extractTransactionAmount(body: String, balance: Double?): Double? {
        val allAmounts = mutableListOf<Double>()
        for (pattern in amountPatterns) {
            for (match in pattern.findAll(body)) {
                val raw = match.groupValues[1].replace(",", "")
                raw.toDoubleOrNull()?.let { allAmounts.add(it) }
            }
        }
        if (allAmounts.isEmpty()) return null
        if (balance != null && allAmounts.size >= 2) {
            return allAmounts.firstOrNull { Math.abs(it - balance) > 0.01 }
                ?: allAmounts.firstOrNull()
        }
        return allAmounts.firstOrNull()
    }

    private fun extractAccountMask(body: String, txType: TransactionType?): String {
        val candidates = accountPatterns
            .flatMap { pattern ->
                pattern.findAll(body).map { match ->
                    AccountCandidate(
                        raw = match.groupValues[1],
                        start = match.range.first,
                        end = match.range.last + 1
                    )
                }.toList()
            }
            .distinctBy { it.start to it.end }

        val selected = candidates.maxByOrNull { accountCandidateScore(body, it, txType) }
            ?: return "****0000"
        val digits = selected.raw.filter(Char::isDigit)
        return if (digits.length >= 4) {
            "****${digits.takeLast(4)}"
        } else {
            "****${digits.padStart(4, '0')}"
        }
    }

    /** Choose the account belonging to this SMS recipient, not the counterparty. */
    private fun accountCandidateScore(
        body: String,
        candidate: AccountCandidate,
        txType: TransactionType?
    ): Int {
        val contextStart = (candidate.start - 80).coerceAtLeast(0)
        val context = body.substring(contextStart, candidate.start).lowercase().trimEnd()
        var score = 0

        // Explicit ownership beats every other clue: "to your account", "on your account", etc.
        if (ownAccountContext.containsMatchIn(context)) {
            score += 100
        }

        val fromAccount = fromAccountContext.containsMatchIn(context)
        if (fromAccount) {
            score += when (txType) {
                TransactionType.DEBIT -> 30
                TransactionType.CREDIT -> -30
                else -> 0
            }
        }

        val toAccount = toAccountContext.containsMatchIn(context)
        if (toAccount) {
            score += when (txType) {
                TransactionType.CREDIT -> 30
                TransactionType.DEBIT -> -30
                else -> 0
            }
        }

        return score
    }

    private fun buildDescription(body: String, txType: TransactionType?): String {
        val cleaned = body
            .replace(Regex("""\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?"""), "")
            .replace(Regex("""(?:ETB|Birr|ብር)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\*{2,}\d{3,4}"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (cleaned.length > 80) cleaned.take(80) + "…" else cleaned
    }
}