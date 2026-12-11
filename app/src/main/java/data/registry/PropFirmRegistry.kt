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
    val marketingSubjectFragments: List<String> = defaultMarketingFragments(),
    /**
     * Short mark drawn on the firm's tile, e.g. "FP" or "5%". The firms' own artwork is
     * trademarked and cannot be bundled, so each firm is identified by a monogram in its own
     * brand colour instead of an approximated logo.
     */
    val monogram: String = displayName.take(2).uppercase(),
    /** Brand colour the tile and the monogram are drawn in. */
    val brandColorHex: String = "#5E6A75"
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
            senderDomains = listOf("fundingpips.com"),
            monogram = "FP",
            brandColorHex = "#1B5AF0"
        ),
        PropFirmInfo(
            code = "FTMO",
            displayName = "FTMO",
            senderDomains = listOf("ftmo.com"),
            monogram = "FTMO",
            brandColorHex = "#0E2A47"
        ),
        PropFirmInfo(
            code = "ALPHA_TRADER",
            displayName = "Alpha Trader / Alpha Funded",
            senderDomains = listOf("alphatraderfutures.com", "alphatraderfirm.com"),
            monogram = "AT",
            brandColorHex = "#F5A623"
        ),
        PropFirmInfo(
            code = "THE5ERS",
            displayName = "The5ers",
            senderDomains = listOf("the5ers.com"),
            monogram = "5%",
            brandColorHex = "#0B6E4F"
        ),
        PropFirmInfo(
            code = "FUNDEDNEXT",
            displayName = "FundedNext",
            senderDomains = listOf("fundednext.com"),
            monogram = "FN",
            brandColorHex = "#7C3AED"
        ),
        PropFirmInfo(
            code = "FUNDINGPIPS_ULTRA",
            displayName = "FundingPips Ultra",
            senderDomains = listOf("fundingpipsultra.com"),
            monogram = "FP+",
            brandColorHex = "#0A2C8C"
        ),
        PropFirmInfo(
            code = "FUNDED_PIPS",
            displayName = "FundedPips",
            senderDomains = listOf("fundedpips.com"),
            monogram = "FPd",
            brandColorHex = "#12694A"
        ),
        PropFirmInfo(
            code = "ALPHA_CAPITAL_GROUP",
            displayName = "Alpha Capital Group",
            senderDomains = listOf("alphacapitalgroup.uk", "alphacapitalgroup.com"),
            monogram = "AC",
            brandColorHex = "#123A6B"
        ),
        PropFirmInfo(
            code = "BRIGHT_FUNDED",
            displayName = "BrightFunded",
            senderDomains = listOf("brightfunded.com"),
            monogram = "BF",
            brandColorHex = "#E0A800"
        ),
        PropFirmInfo(
            code = "INSTANT_FUNDING",
            displayName = "Instant Funding",
            senderDomains = listOf("instantfunding.com"),
            monogram = "IF",
            brandColorHex = "#0E7C86"
        ),
        PropFirmInfo(
            code = "FUNDED_TRADING_PLUS",
            displayName = "Funded Trading Plus",
            senderDomains = listOf("fundedtradingplus.com"),
            monogram = "F+",
            brandColorHex = "#B02A37"
        ),
        PropFirmInfo(
            code = "E8_MARKETS",
            displayName = "E8 Markets",
            senderDomains = listOf("e8markets.com"),
            monogram = "E8",
            brandColorHex = "#0F172A"
        ),
        PropFirmInfo(
            code = "MENT_FUNDING",
            displayName = "Ment Funding",
            senderDomains = listOf("mentfunding.com"),
            monogram = "MF",
            brandColorHex = "#1F6FEB"
        ),
        PropFirmInfo(
            code = "FUNDING_TICKS",
            displayName = "FundingTicks",
            senderDomains = listOf("fundingticks.com"),
            monogram = "FT",
            brandColorHex = "#1D4ED8"
        ),
        PropFirmInfo(
            code = "GOAT_FUNDED",
            displayName = "Goat Funded Trader",
            senderDomains = listOf("goatfundedtrader.com"),
            monogram = "GF",
            brandColorHex = "#374151"
        ),
        PropFirmInfo(
            code = "BLUEBERRY_FUND",
            displayName = "Blueberry Funded",
            senderDomains = listOf("blueberryfunded.com"),
            monogram = "BB",
            brandColorHex = "#1E40AF"
        ),
        PropFirmInfo(
            code = "HYRO_TRAILER",
            displayName = "HYRO Trader",
            senderDomains = listOf("hyrotrader.com"),
            monogram = "HY",
            brandColorHex = "#0891B2"
        ),
        PropFirmInfo(
            code = "FINTONEI",
            displayName = "Fintokei",
            senderDomains = listOf("fintokei.com"),
            monogram = "FK",
            brandColorHex = "#C2410C"
        ),
        PropFirmInfo(
            code = "REDXFUNDED",
            displayName = "RedXFunder",
            senderDomains = listOf("redxfunder.com", "redxfunded.com"),
            monogram = "RX",
            brandColorHex = "#DC2626"
        ),
        PropFirmInfo(
            code = "OANDA_PROP_TRADER",
            displayName = "OANDA Prop Trader",
            senderDomains = listOf("oanda.com"),
            monogram = "OA",
            brandColorHex = "#0B5FFF"
        ),
        PropFirmInfo(
            code = "GFT_FUNDING",
            displayName = "GFT Funding",
            senderDomains = listOf("gftfunding.com"),
            monogram = "GFT",
            brandColorHex = "#047857"
        ),
        PropFirmInfo(
            code = "EQUITY_EDGE",
            displayName = "Equity Edge",
            // equityedge.io is the client area/support domain; equityedge.co.uk carries the
            // marketing mail. Both are the same firm, so both must resolve.
            senderDomains = listOf("equityedge.io", "equityedge.co.uk"),
            monogram = "EE",
            brandColorHex = "#6D28D9"
        ),
        PropFirmInfo(
            code = "FUNDED_TRADER_EN",
            displayName = "FundedTrader",
            senderDomains = listOf("fundedtrader.com", "fundedtrader.io"),
            monogram = "FDE",
            brandColorHex = "#334155"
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
