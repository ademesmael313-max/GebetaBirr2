package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Mask used when an SMS gives no safe way to identify the user's own account. */
private const val UNKNOWN_ACCOUNT_MASK = "****0000"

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
        "transferred to you", "transferred to your", "inflow", "ገቢ", "deposit", "credit transfer",
        "funded", "topped up", "top-up", "recharge", "credit transaction"
    )

    private val debitKeywords = listOf(
        "debited", "paid", "withdrawn", "sent", "outgoing", "outbound",
        "dr.", "dr ", "payment of", "purchase", "ወጪ", "debit transfer",
        "withdrawal", "charged", "fee", "bought", "airtime", "debit transaction",
        // Plain transfer notices ("You have successfully transferred ... from account A to
        // account B") move money out of the customer's account. Incoming variants that say
        // "transferred to you/your" are matched by the credit keywords above and win the tie.
        "transferred"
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

    private val genericGreetingNames = setOf(
        "customer",
        "valued customer",
        "dear customer",
        "sir",
        "madam",
        "sir/madam",
        "sir or madam",
        "user",
        "client",
        "account holder"
    )
    private val accountHolderGreeting = Regex("\\bDear\\s+", RegexOption.IGNORE_CASE)
    private val accountHolderNameStop = Regex(
        """\s+(?=(?:you\b|your\b|please\b|kindly\b|account\b|wallet\b|transaction\b|balance\b|current\s+balance\b|available\s+balance\b|a\s+(?:debit|credit|transaction)\b|an\s+(?:debit|credit|transaction)\b|has\b|is\b|was\b|received\b|credited\b|debited\b|transferred\b|paid\b|sent\b|withdrawn\b|deposited\b|ETB\b|Birr\b|ብር))""",
        RegexOption.IGNORE_CASE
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

    private data class AccountResult(
        val ownMask: String,
        val counterpartyMask: String? = null,
        val counterpartyName: String? = null
    )

    fun parse(sender: String, body: String, timestamp: Long): ParsedSms? {
        if (BankRegistry.shouldIgnoreSmsSender(sender)) return null
        val bankInfo = BankRegistry.findBySender(sender) ?: return null
        val bodyLower = body.lowercase()

        val balance = extractBalance(body)
        val txType = detectTransactionType(bodyLower)
        val ambiguousDirection = hasAmbiguousTransactionDirection(bodyLower)
        // If an amount is present but its direction is unclear, keep it available for the review
        // queue. A balance-only notice remains a balance update, not a transaction candidate.
        val extractedAmount = extractTransactionAmount(body, balance)
        val txAmount = when {
            txType != null -> extractedAmount
            balance == null -> extractedAmount
            extractedAmount != null && Math.abs(extractedAmount - balance) > 0.01 -> extractedAmount
            else -> null
        }

        if (balance == null && txAmount == null) return null

        val accounts = extractAccounts(body, txType)
        val accountHolderName = extractAccountHolderName(body)
        val description = buildDescription(body, txType)

        return ParsedSms(
            bankCode = bankInfo.code,
            accountMask = accounts.ownMask,
            transactionType = txType,
            transactionAmount = txAmount,
            balance = balance,
            description = description,
            timestamp = timestamp,
            counterpartyName = accounts.counterpartyName,
            counterpartyMask = accounts.counterpartyMask,
            accountHolderName = accountHolderName,
            rawBody = body,
            reviewReason = if (ambiguousDirection) {
                "Conflicting credit and debit wording; verify the transaction direction."
            } else {
                null
            }
        )
    }

    /**
     * Reads a customer's name from the greeting used by some banks (for example, "Dear Ada Lovelace").
     * Generic greetings are ignored so they never appear as a transaction party name.
     */
    fun extractAccountHolderName(body: String): String? {
        val greeting = accountHolderGreeting.find(body) ?: return null
        val rest = body.substring(greeting.range.last + 1)
        val stopAtPhrase = accountHolderNameStop.find(rest)?.range?.first
        val stopAtDelimiter = rest.indexOfAny(charArrayOf(',', ':', '\n', '\r'))
            .takeIf { it >= 0 }
        val end = listOfNotNull(stopAtPhrase, stopAtDelimiter).minOrNull() ?: rest.length
        val name = rest.substring(0, end)
            .trim()
            .trimEnd('.', ';', '-', ' ')
            .replace(Regex("\\s+"), " ")
        if (name.length !in 2..60 || name.count(Char::isLetter) < 2) return null
        if (name.any { it.isDigit() || it == '*' }) return null
        if (name.lowercase(Locale.ROOT) in genericGreetingNames) return null
        return name
    }

    /** Used only for messages from known financial senders that the parser could not classify. */
    fun looksLikeFinancialMessage(body: String): Boolean {
        val bodyLower = body.lowercase()
        val hasTransactionLanguage = (creditKeywords + debitKeywords).any { keyword ->
            bodyLower.contains(keyword)
        }
        val hasNumber = body.any(Char::isDigit)
        val hasCurrency = Regex("(?:ETB|Birr|ብር)", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val hasBalanceLanguage = balancePatterns.any { it.containsMatchIn(body) }
        return hasBalanceLanguage || (hasNumber && (hasTransactionLanguage || hasCurrency))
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

    private fun hasAmbiguousTransactionDirection(bodyLower: String): Boolean {
        val creditScore = creditKeywords.count { bodyLower.contains(it) }
        val debitScore = debitKeywords.count { bodyLower.contains(it) }
        if (creditScore == 0 || debitScore == 0 || creditScore != debitScore) return false

        // The broad debit keyword "transferred" also occurs inside credit notices such as
        // "transferred to your account". Specific one-sided language resolves that overlap.
        val explicitCredit = listOf("transferred to you", "transferred to your", "received", "credited")
            .any { phrase -> bodyLower.contains(phrase) }
        val explicitDebit = listOf("transferred from", "debited", "withdrawn", "paid", "sent")
            .any { phrase -> bodyLower.contains(phrase) }
        return explicitCredit == explicitDebit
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

    /**
     * Decides which account in the SMS belongs to the user and which one is the transfer
     * counterparty. The counterparty mask/name are recorded on the TRANSACTION only — they must
     * never become (or select) an account row.
     */
    private fun extractAccounts(body: String, txType: TransactionType?): AccountResult {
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

        // Messages without an account ID can still carry the balance; repository matching will
        // attach this placeholder to the bank's existing account when possible.
        if (candidates.isEmpty()) return AccountResult(UNKNOWN_ACCOUNT_MASK)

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

        // 1. An explicit "your account/wallet/phone" is the strongest ownership clue.
        val owned = scored.filter { it.explicitlyOwned }
        if (owned.size == 1) return buildResult(body, owned.single(), scored, txType)
        if (owned.isNotEmpty() && owned.map { maskFor(it.candidate) }.distinct().size == 1) {
            return buildResult(body, owned.first(), scored, txType)
        }

        // 2. A single account ID: keep it unless it is clearly the counterparty. The SMS balance
        //    can still be associated with the user's known account via the placeholder fallback,
        //    while the counterparty ID stays attached to the transaction.
        if (scored.size == 1) {
            val only = scored.single()
            val isClearlyCounterparty = when (txType) {
                TransactionType.CREDIT -> only.from && !only.to
                TransactionType.DEBIT -> only.to && !only.from
                null -> only.from || only.to
            }
            return if (isClearlyCounterparty) {
                AccountResult(
                    ownMask = UNKNOWN_ACCOUNT_MASK,
                    counterpartyMask = maskFor(only.candidate),
                    counterpartyName = trailingName(body, only.candidate)
                )
            } else {
                buildResult(body, only, scored, txType)
            }
        }

        // 3. Direction from the transfer wording: a debit leaves your account (the "from" side),
        //    a credit arrives at it (the "to" side).
        if (txType != null) {
            val directionalOwn = when (txType) {
                TransactionType.DEBIT -> scored.filter { it.from && !it.to }
                TransactionType.CREDIT -> scored.filter { it.to && !it.from }
                else -> emptyList()
            }
            if (directionalOwn.size == 1) return buildResult(body, directionalOwn.single(), scored, txType)
        }

        // 4. CBE-style messages name only the other party. With exactly two accounts where just
        //    one carries a trailing "(Name)", the unnamed account is the customer's own.
        if (scored.size == 2) {
            val withName = scored.filter { trailingName(body, it.candidate) != null }
            if (withName.size == 1) {
                val own = scored.first { candidate -> candidate !in withName }
                return buildResult(body, own, scored, txType)
            }
        }

        // 5. Without any role wording, fall back to the normal transfer ordering: debits
        //    originate from the first account, credits go to the last.
        val hasRoleWording = scored.any { it.from || it.to }
        if (!hasRoleWording) {
            when (txType) {
                TransactionType.DEBIT -> return AccountResult(maskFor(scored.first().candidate))
                TransactionType.CREDIT -> return AccountResult(maskFor(scored.last().candidate))
                else -> Unit
            }
        }

        // 6. Ambiguous multi-account message: attach it to the bank's known account through the
        //    placeholder instead of dropping it or inventing an account for a sender/receiver ID.
        return AccountResult(UNKNOWN_ACCOUNT_MASK)
    }

    /** Combines the chosen own account with the counterparty (the "other" account in the SMS). */
    private fun buildResult(
        body: String,
        own: CandidateContext,
        scored: List<CandidateContext>,
        txType: TransactionType?
    ): AccountResult {
        val ownMask = maskFor(own.candidate)
        val others = scored.filter { maskFor(it.candidate) != ownMask }
        val counterparty = when (txType) {
            TransactionType.CREDIT ->
                others.firstOrNull { it.from && !it.to } ?: others.firstOrNull()
            TransactionType.DEBIT ->
                others.firstOrNull { it.to && !it.from } ?: others.firstOrNull()
            else ->
                others.firstOrNull { (it.from && !it.to) || (it.to && !it.from) } ?: others.firstOrNull()
        } ?: return AccountResult(ownMask)
        return AccountResult(
            ownMask = ownMask,
            counterpartyMask = maskFor(counterparty.candidate),
            counterpartyName = trailingName(body, counterparty.candidate)
        )
    }

    /**
     * Extract the name in parentheses or square brackets directly after an account ID. Parse the
     * delimiters directly: Android's ICU regex engine rejected the former bracket character class
     * while constructing this parser, which caused the app to crash during navigation startup.
     */
    private fun trailingName(body: String, candidate: AccountCandidate): String? {
        if (candidate.end >= body.length) return null
        val rest = body.substring(candidate.end).trimStart()
        val closingDelimiter = when (rest.firstOrNull()) {
            '(' -> ')'
            '[' -> ']'
            else -> return null
        }
        val closingIndex = rest.indexOf(closingDelimiter, startIndex = 1)
        if (closingIndex < 0) return null

        val name = rest.substring(1, closingIndex).trim()
        if (name.length !in 2..60) return null
        if (name.count { it.isLetter() } < 2) return null
        if (name.contains('*')) return null
        return name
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
