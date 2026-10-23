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
        "credited", "received", "incoming", "inbound", "deposited", "cr.", "cr ",
        "transferred to you", "inflow", "ገቢ", "deposit", "credit transfer",
        "funded", "topped up", "top-up", "recharge", "credit transaction"
    )

    private val debitKeywords = listOf(
        "debited", "paid", "withdrawn", "sent", "outgoing", "outbound",
        "dr.", "dr ", "payment of", "purchase", "ወጪ", "debit transfer",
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
    // Many SMS omit the word "account" and write e.g. "from ****5839 to ****3502".
    private val directFromContext = Regex("""(?:^|\b)from\s*[:=,\-]?$""", RegexOption.IGNORE_CASE)
    private val directToContext = Regex("""(?:^|\b)to\s*[:=,\-]?$""", RegexOption.IGNORE_CASE)
    private val senderAccountContext = Regex(
        """(?:sender|source)(?:['’]s)?(?:\s+(?:account|a/c|acct|wallet|phone(?:\s+number)?|mobile(?:\s+number)?))?(?:\s+(?:number|no\.?))?\s*[:=,\-]?$""",
        RegexOption.IGNORE_CASE
    )
    private val receiverAccountContext = Regex(
        """(?:receiver|recipient|beneficiary|destination)(?:['’]s)?(?:\s+(?:account|a/c|acct|wallet|phone(?:\s+number)?|mobile(?:\s+number)?))?(?:\s+(?:number|no\.?))?\s*[:=,\-]?$""",
        RegexOption.IGNORE_CASE
    )

    private data class AccountCandidate(
        val raw: String,
        val start: Int,
        val end: Int
    )

    private data class CandidateContext(
        val candidate: AccountCandidate,
        val score: Int,
        val explicitlyOwned: Boolean,
        val from: Boolean,
        val to: Boolean
    )

    fun parse(sender: String, body: String, timestamp: Long): ParsedSms? {
        val bankInfo = BankRegistry.findBySender(sender) ?: return null
        val bodyLower = body.lowercase()

        val balance = extractBalance(body)
        val txType = detectTransactionType(bodyLower)
        val txAmount = if (txType != null) extractTransactionAmount(body, balance) else null
        val accountMask = extractAccountMask(body, txType) ?: return null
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

    private fun extractAccountMask(body: String, txType: TransactionType?): String? {
        val candidates = accountPatterns
            .flatMap { pattern ->
                pattern.findAll(body).mapNotNull { match ->
                    match.groups[1]?.let { accountGroup ->
                        AccountCandidate(
                            raw = accountGroup.value,
                            start = accountGroup.range.first,
                            end = accountGroup.range.last + 1
                        )
                    }
                }.toList()
            }
            .distinctBy { it.start to it.end }
            .sortedBy { it.start }

        // Messages without an account ID can still carry the recipient's balance; repository
        // matching will attach this placeholder to the bank's existing account when possible.
        if (candidates.isEmpty()) return "****0000"

        val scored = candidates.map { candidate ->
            val context = accountCandidateContext(body, candidate)
            CandidateContext(
                candidate = candidate,
                score = accountCandidateScore(context, txType),
                explicitlyOwned = ownAccountContext.containsMatchIn(context),
                from = hasFromContext(context),
                to = hasToContext(context)
            )
        }

        // An explicit "your account/wallet/phone" is the strongest ownership clue.
        val owned = scored.filter { it.explicitlyOwned }
        if (owned.size == 1) return maskFor(owned.single().candidate)
        if (owned.isNotEmpty() && owned.map { maskFor(it.candidate) }.distinct().size == 1) {
            return maskFor(owned.first().candidate)
        }

        if (scored.size == 1) {
            val only = scored.single()
            val isClearlyCounterparty = when (txType) {
                TransactionType.CREDIT -> only.from && !only.to
                TransactionType.DEBIT -> only.to && !only.from
                null -> only.from || only.to
            }
            // Never create a sender/receiver account row from a mask explicitly identified as
            // the counterparty. The SMS balance can still be associated with the user's known
            // account via the unknown-mask fallback.
            return if (isClearlyCounterparty) "****0000" else maskFor(only.candidate)
        }

        val highestScore = scored.maxOf { it.score }
        val best = scored.filter { it.score == highestScore }
        if (highestScore >= 0 && best.size == 1) {
            return maskFor(best.single().candidate)
        }

        val hasRoleWording = scored.any { it.from || it.to }
        if (hasRoleWording && highestScore <= 0) {
            // We know these IDs are sender/receiver references, but the message lacks enough
            // information to safely decide which one belongs to the SMS recipient.
            return null
        }

        // If ownership wording is absent, use the normal transfer ordering: debits originate
        // from the first account, credits go to the last. If the SMS has no direction, skip an
        // ambiguous multi-account message rather than adding a counterparty balance.
        return when (txType) {
            TransactionType.DEBIT -> maskFor(candidates.first())
            TransactionType.CREDIT -> maskFor(candidates.last())
            null -> null
        }
    }

    /** Text immediately before the account ID contains its ownership or transfer role. */
    private fun accountCandidateContext(body: String, candidate: AccountCandidate): String {
        val contextStart = (candidate.start - 80).coerceAtLeast(0)
        return body.substring(contextStart, candidate.start).lowercase().trimEnd()
    }

    private fun hasFromContext(context: String): Boolean =
        fromAccountContext.containsMatchIn(context) ||
            directFromContext.containsMatchIn(context) ||
            senderAccountContext.containsMatchIn(context)

    private fun hasToContext(context: String): Boolean =
        toAccountContext.containsMatchIn(context) ||
            directToContext.containsMatchIn(context) ||
            receiverAccountContext.containsMatchIn(context)

    private fun accountCandidateScore(context: String, txType: TransactionType?): Int {
        var score = 0

        // Explicit ownership beats every other clue: "to your account", "on your account", etc.
        if (ownAccountContext.containsMatchIn(context)) score += 100

        if (hasFromContext(context)) {
            score += when (txType) {
                TransactionType.DEBIT -> 30
                TransactionType.CREDIT -> -30
                null -> 0
            }
        }

        if (hasToContext(context)) {
            score += when (txType) {
                TransactionType.CREDIT -> 30
                TransactionType.DEBIT -> -30
                null -> 0
            }
        }

        return score
    }

    private fun maskFor(candidate: AccountCandidate): String {
        val digits = candidate.raw.filter(Char::isDigit)
        return if (digits.length >= 4) {
            "****${digits.takeLast(4)}"
        } else {
            "****${digits.padStart(4, '0')}"
        }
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