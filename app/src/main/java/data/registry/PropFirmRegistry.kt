package com.gebetabirr.ethiopia.data.registry

/**
 * A proprietary-trading firm whose transactional email GebetaBirr can recognise.
 *
 * Only transactional mail is used: purchase receipts, account credentials, phase results,
 * rule breaches, and payout notices. Marketing blasts from the same domains are rejected by
 * the classifier, which is why marketing subjects are listed explicitly here.
 */
data class PropFirmInfo(
    val code: String,
    val displayName: String,
    /** Domains owned by the firm. Matched against the sender's domain, never against the body. */
    val senderDomains: List<String>,
    /** Lower-case fragments that must never appear in a subject for it to count as transactional. */
    val marketingSubjectFragments: List<String> = defaultMarketingFragments()
)

private fun defaultMarketingFragments() = listOf(
    "sale", "off", "discount", "promo", "coupon", "code", "%",
    "subscribe", "newsletter", "webinar", "bootcamp", "giveaway", "winner",
    "last chance", "expires tonight", "limited time", "black friday", "free account",
    "free ", "claim your", "refer a friend", "affiliate", "blog", "podcast",
    "unsubscribe", "why i left", "interview", "tips", "market update", "this week"
)

object PropFirmRegistry {

    private val defaultFirms = listOf(
        PropFirmInfo(
            code = "FUNDINGPIPS",
            displayName = "FundingPips",
            senderDomains = listOf("fundingpips.com")
        ),
        PropFirmInfo(
            code = "FTMO",
            displayName = "FTMO",
            senderDomains = listOf("ftmo.com")
        ),
        PropFirmInfo(
            code = "ALPHA_TRADER",
            displayName = "Alpha Trader / Alpha Funded",
            senderDomains = listOf("alphatraderfutures.com", "alphatraderfirm.com")
        ),
        PropFirmInfo(
            code = "THE5ERS",
            displayName = "The5ers",
            senderDomains = listOf("the5ers.com")
        ),
        PropFirmInfo(
            code = "FUNDEDNEXT",
            displayName = "FundedNext",
            senderDomains = listOf("fundednext.com")
        ),
        PropFirmInfo(
            code = "FUNDINGPIPS_ULTRA",
            displayName = "FundingPips Ultra",
            senderDomains = listOf("fundingpipsultra.com")
        ),
        PropFirmInfo(
            code = "FUNDED_PIPS",
            displayName = "FundedPips",
            senderDomains = listOf("fundedpips.com")
        ),
        PropFirmInfo(
            code = "ALPHA_CAPITAL_GROUP",
            displayName = "Alpha Capital Group",
            senderDomains = listOf("alphacapitalgroup.uk", "alphacapitalgroup.com")
        ),
        PropFirmInfo(
            code = "BRIGHT_FUNDED",
            displayName = "BrightFunded",
            senderDomains = listOf("brightfunded.com")
        ),
        PropFirmInfo(
            code = "INSTANT_FUNDING",
            displayName = "Instant Funding",
            senderDomains = listOf("instantfunding.com")
        ),
        PropFirmInfo(
            code = "FUNDED_TRADING_PLUS",
            displayName = "Funded Trading Plus",
            senderDomains = listOf("fundedtradingplus.com")
        ),
        PropFirmInfo(
            code = "E8_MARKETS",
            displayName = "E8 Markets",
            senderDomains = listOf("e8markets.com")
        ),
        PropFirmInfo(
            code = "MENT_FUNDING",
            displayName = "Ment Funding",
            senderDomains = listOf("mentfunding.com")
        ),
        PropFirmInfo(
            code = "FUNDING_TICKS",
            displayName = "FundingTicks",
            senderDomains = listOf("fundingticks.com")
        ),
        PropFirmInfo(
            code = "GOAT_FUNDED",
            displayName = "Goat Funded Trader",
            senderDomains = listOf("goatfundedtrader.com")
        ),
        PropFirmInfo(
            code = "BLUEBERRY_FUND",
            displayName = "Blueberry Funded",
            senderDomains = listOf("blueberryfunded.com")
        ),
        PropFirmInfo(
            code = "HYRO_TRAILER",
            displayName = "HYRO Trader",
            senderDomains = listOf("hyrotrader.com")
        ),
        PropFirmInfo(
            code = "FINTONEI",
            displayName = "Fintokei",
            senderDomains = listOf("fintokei.com")
        ),
        PropFirmInfo(
            code = "REDXFUNDED",
            displayName = "RedXFunder",
            senderDomains = listOf("redxfunder.com", "redxfunded.com")
        ),
        PropFirmInfo(
            code = "OANDA_PROP_TRADER",
            displayName = "OANDA Prop Trader",
            senderDomains = listOf("oanda.com")
        ),
        PropFirmInfo(
            code = "GFT_FUNDING",
            displayName = "GFT Funding",
            senderDomains = listOf("gftfunding.com")
        ),
        PropFirmInfo(
            code = "EQUITY_EDGE",
            displayName = "Equity Edge",
            // equityedge.io is the client area/support domain; equityedge.co.uk carries the
            // marketing mail. Both are the same firm, so both must resolve.
            senderDomains = listOf("equityedge.io", "equityedge.co.uk")
        ),
        PropFirmInfo(
            code = "FUNDED_TRADER_EN",
            displayName = "FundedTrader",
            senderDomains = listOf("fundedtrader.com", "fundedtrader.io")
        )
    )

    private val byDomain: Map<String, PropFirmInfo> = buildMap {
        defaultFirms.forEach { firm ->
            firm.senderDomains.forEach { domain -> put(domain, firm) }
        }
    }

    private val byCode: Map<String, PropFirmInfo> =
        defaultFirms.associateBy { it.code }

    private val byDisplayName: Map<String, PropFirmInfo> =
        defaultFirms.associateBy { it.displayName.lowercase() }

    fun fromSenderEmail(email: String): PropFirmInfo? {
        val domain = email.substringAfterLast('@', "")
            .substringBefore('>')
            .trim()
            .lowercase()
        if (domain.isEmpty()) return null

        // Match the most specific (longest) registered domain so sub-domains such as
        // app.fundingpips.com resolve to FundingPips instead of falling through.
        byDomain[domain]?.let { return it }
        return byDomain.entries
            .filter { (registered, _) -> domain.endsWith(".$registered") }
            .maxByOrNull { it.key.length }
            ?.value
    }

    fun fromCode(code: String): PropFirmInfo? = byCode[code]

    fun fromDisplayName(name: String): PropFirmInfo? = byDisplayName[name.lowercase()]

    fun all(): List<PropFirmInfo> = defaultFirms

    fun displayName(code: String): String = byCode[code]?.displayName ?: code
}
