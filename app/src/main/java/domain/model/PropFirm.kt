package com.gebetabirr.ethiopia.domain.model

import java.util.Locale

enum class PropFirm(
    val code: String,
    val displayName: String,
    val searchTerms: List<String>,
    private val senderDomains: List<String>,
    private val senderAliases: List<String>,
    private val contentAliases: List<String> = senderAliases
) {
    FTMO(
        "ftmo", "FTMO", listOf("FTMO", "ftmo.com"), listOf("ftmo.com"), listOf("ftmo")
    ),
    FUNDEDNEXT(
        "fundednext", "FundedNext", listOf("FundedNext", "Funded Next", "fundednext.com"),
        listOf("fundednext.com"), listOf("fundednext", "funded next")
    ),
    TOPSTEP(
        "topstep", "Topstep", listOf("Topstep", "topstep.com"), listOf("topstep.com"), listOf("topstep")
    ),
    THE5ERS(
        "the5ers", "The5ers", listOf("The5ers", "The 5ers", "the5ers.com"),
        listOf("the5ers.com"), listOf("the5ers", "the 5ers")
    ),
    FUNDING_PIPS(
        "funding_pips", "Funding Pips", listOf("Funding Pips", "FundingPips", "fundingpips.com"),
        listOf("fundingpips.com"), listOf("funding pips", "fundingpips")
    ),
    MAVEN(
        "maven", "Maven", listOf("Maven", "Maven Trading", "maventrading.com"),
        listOf("maventrading.com"), listOf("maven"), listOf("maven trading", "maventrading")
    ),
    EQUITY_EDGE(
        "equity_edge", "Equity Edge", listOf("Equity Edge", "EquityEdge", "equityedge.com", "equityedge.io"),
        listOf("equityedge.com", "equityedge.io"), listOf("equity edge", "equityedge")
    );

    fun gmailQuery(): String {
        val brandTerms = searchTerms.joinToString(" ") { term ->
            if (term.contains(' ')) "\"$term\"" else term
        }
        return "{$brandTerms} {balance equity profit profits payout payouts withdrawal withdrawals drawdown loss risk limit account challenge phase funded evaluation performance progress objective objectives daily maximum \"trading days\"}"
    }

    companion object {
        /** Recognize configured firm domains or explicit brand names in the message metadata/body. */
        fun fromEmail(email: ExchangeEmail): PropFirm? {
            val domain = senderDomain(email.sender)
            val senderAndSubject = normalize("${email.sender} ${email.subject}")
            val body = normalize(email.body.take(MAX_BODY_CHARS))

            val domainMatch = entries.firstOrNull { firm ->
                domain != null && firm.senderDomains.any { accepted ->
                    domain == accepted || domain.endsWith(".$accepted")
                }
            }
            if (domainMatch != null) return domainMatch

            val metadataMatches = entries.filter { firm ->
                firm.senderAliases.any { alias -> containsPhrase(senderAndSubject, alias) }
            }
            if (metadataMatches.isNotEmpty()) return metadataMatches.singleOrNull()

            val contentMatches = entries.filter { firm ->
                firm.contentAliases.any { alias -> containsPhrase(body, alias) }
            }
            return contentMatches.singleOrNull()
        }

        private fun senderDomain(sender: String): String? {
            val address = Regex(
                "[A-Z0-9._%+-]+@([A-Z0-9.-]+\\.[A-Z]{2,})",
                RegexOption.IGNORE_CASE
            ).find(sender)?.groupValues?.getOrNull(1) ?: return null
            return address.lowercase(Locale.ROOT).trimEnd('.', '>', ')', ']', ' ', '\t', '\n')
        }

        private fun normalize(value: String): String = value
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

        private fun containsPhrase(normalizedText: String, phrase: String): Boolean {
            val normalizedPhrase = normalize(phrase)
            return normalizedPhrase.isNotBlank() &&
                " $normalizedText ".contains(" $normalizedPhrase ")
        }

        private const val MAX_BODY_CHARS = 20_000
    }
}
