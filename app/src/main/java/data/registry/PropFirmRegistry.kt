package com.gebetabirr.ethiopia.data.registry

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.gebetabirr.ethiopia.R

/**
 * A proprietary-trading firm whose transactional email GebetaBirr can recognise.
 *
 * Only transactional mail is used: purchase receipts, account credentials, phase results,
 * rule breaches, and payout notices. Marketing blasts from the same domains are rejected by
 * the classifier, which is why marketing subjects are listed explicitly here.
 */
data class PropFirmInfo(
    val code: String,
    @StringRes val displayNameResId: Int,
    /** Domains owned by the firm. Matched against the sender's domain, never against the body. */
    val senderDomains: List<String>,
    /** Lower-case fragments that must never appear in a subject for it to count as transactional. */
    val marketingSubjectFragments: List<String> = defaultMarketingFragments(),
    /** Short mark used as a fallback if no bundled logo is available. */
    val monogram: String = code.take(2).uppercase(),
    /** Brand colour the tile and fallback monogram are drawn in. */
    val brandColorHex: String = "#5E6A75",
    /** Verified, permitted-to-bundle logo asset; null deliberately keeps the brand-colour monogram. */
    @DrawableRes val logoResId: Int? = null,
    /** Optional background for a transparent mark, chosen to preserve its native contrast. */
    val logoBackgroundColorHex: String? = null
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
            displayNameResId = R.string.prop_firm_name_fundingpips,
            senderDomains = listOf("fundingpips.com"),
            monogram = "FP",
            brandColorHex = "#1B5AF0",
            logoResId = R.drawable.ic_logo_prop_fundingpips,
            logoBackgroundColorHex = "#141361"
        ),
        PropFirmInfo(
            code = "FTMO",
            displayNameResId = R.string.prop_firm_name_ftmo,
            senderDomains = listOf("ftmo.com"),
            monogram = "FTMO",
            brandColorHex = "#0E2A47",
        ),
        PropFirmInfo(
            code = "ALPHA_TRADER",
            displayNameResId = R.string.prop_firm_name_alpha_trader,
            // Keep these domains distinct from the separately registered Alpha Funded brand.
            senderDomains = listOf("alphatraderfutures.com", "alphatraderfirm.com"),
            monogram = "AT",
            brandColorHex = "#F5A623"
        ),
        PropFirmInfo(
            code = "ALPHA_FUNDED",
            displayNameResId = R.string.prop_firm_name_alpha_funded,
            senderDomains = listOf("alphafunded.com"),
            monogram = "AF",
            brandColorHex = "#33384F"
        ),
        PropFirmInfo(
            code = "THE5ERS",
            displayNameResId = R.string.prop_firm_name_the5ers,
            senderDomains = listOf("the5ers.com"),
            monogram = "5%",
            brandColorHex = "#0B6E4F",
        ),
        PropFirmInfo(
            code = "FUNDEDNEXT",
            displayNameResId = R.string.prop_firm_name_fundednext,
            senderDomains = listOf("fundednext.com"),
            monogram = "FN",
            brandColorHex = "#7C3AED",
            logoResId = R.drawable.ic_logo_prop_fundednext,
            logoBackgroundColorHex = "#FFFFFF"
        ),
        PropFirmInfo(
            code = "FUNDINGPIPS_ULTRA",
            displayNameResId = R.string.prop_firm_name_fundingpips_ultra,
            senderDomains = listOf("fundingpipsultra.com"),
            monogram = "FP+",
            brandColorHex = "#0A2C8C"
        ),
        PropFirmInfo(
            code = "FUNDED_PIPS",
            displayNameResId = R.string.prop_firm_name_funded_pips,
            senderDomains = listOf("fundedpips.com"),
            monogram = "FPd",
            brandColorHex = "#12694A"
        ),
        PropFirmInfo(
            code = "ALPHA_CAPITAL_GROUP",
            displayNameResId = R.string.prop_firm_name_alpha_capital_group,
            senderDomains = listOf("alphacapitalgroup.uk", "alphacapitalgroup.com"),
            monogram = "AC",
            brandColorHex = "#123A6B",
        ),
        PropFirmInfo(
            code = "BRIGHT_FUNDED",
            displayNameResId = R.string.prop_firm_name_brightfunded,
            senderDomains = listOf("brightfunded.com"),
            monogram = "BF",
            brandColorHex = "#E0A800",
        ),
        PropFirmInfo(
            code = "INSTANT_FUNDING",
            displayNameResId = R.string.prop_firm_name_instant_funding,
            senderDomains = listOf("instantfunding.com"),
            monogram = "IF",
            brandColorHex = "#0E7C86",
        ),
        PropFirmInfo(
            code = "FUNDED_TRADING_PLUS",
            displayNameResId = R.string.prop_firm_name_funded_trading_plus,
            senderDomains = listOf("fundedtradingplus.com"),
            monogram = "F+",
            brandColorHex = "#B02A37",
        ),
        PropFirmInfo(
            code = "E8_MARKETS",
            displayNameResId = R.string.prop_firm_name_e8_markets,
            senderDomains = listOf("e8markets.com"),
            monogram = "E8",
            brandColorHex = "#0F172A",
            logoResId = R.drawable.ic_logo_prop_e8_markets,
            logoBackgroundColorHex = "#262729"
        ),
        PropFirmInfo(
            code = "MENT_FUNDING",
            displayNameResId = R.string.prop_firm_name_ment_funding,
            senderDomains = listOf("mentfunding.com"),
            monogram = "MF",
            brandColorHex = "#1F6FEB",
            logoResId = R.drawable.ic_logo_prop_ment_funding,
            logoBackgroundColorHex = "#0D2141"
        ),
        PropFirmInfo(
            code = "FUNDING_TICKS",
            displayNameResId = R.string.prop_firm_name_funding_ticks,
            senderDomains = listOf("fundingticks.com"),
            monogram = "FT",
            brandColorHex = "#1D4ED8"
        ),
        PropFirmInfo(
            code = "GOAT_FUNDED",
            displayNameResId = R.string.prop_firm_name_goat_funded,
            senderDomains = listOf("goatfundedtrader.com"),
            monogram = "GF",
            brandColorHex = "#374151",
        ),
        PropFirmInfo(
            code = "BLUEBERRY_FUND",
            displayNameResId = R.string.prop_firm_name_blueberry_funded,
            senderDomains = listOf("blueberryfunded.com"),
            monogram = "BB",
            brandColorHex = "#1E40AF",
        ),
        PropFirmInfo(
            code = "HYRO_TRAILER",
            displayNameResId = R.string.prop_firm_name_hyro_trader,
            senderDomains = listOf("hyrotrader.com"),
            monogram = "HY",
            brandColorHex = "#0891B2",
        ),
        PropFirmInfo(
            code = "FINTONEI",
            displayNameResId = R.string.prop_firm_name_fintokei,
            senderDomains = listOf("fintokei.com"),
            monogram = "FK",
            brandColorHex = "#C2410C",
        ),
        PropFirmInfo(
            code = "REDXFUNDED",
            displayNameResId = R.string.prop_firm_name_redxfunder,
            senderDomains = listOf("redxfunder.com", "redxfunded.com"),
            monogram = "RX",
            brandColorHex = "#DC2626"
        ),
        PropFirmInfo(
            code = "OANDA_PROP_TRADER",
            displayNameResId = R.string.prop_firm_name_oanda_prop_trader,
            senderDomains = listOf("oanda.com"),
            monogram = "OA",
            brandColorHex = "#0B5FFF"
        ),
        PropFirmInfo(
            code = "GFT_FUNDING",
            displayNameResId = R.string.prop_firm_name_gft_funding,
            senderDomains = listOf("gftfunding.com"),
            monogram = "GFT",
            brandColorHex = "#047857"
        ),
        PropFirmInfo(
            code = "EQUITY_EDGE",
            displayNameResId = R.string.prop_firm_name_equity_edge,
            // equityedge.io is the client area/support domain; equityedge.co.uk carries the
            // marketing mail. Both are the same firm, so both must resolve.
            senderDomains = listOf("equityedge.io", "equityedge.co.uk"),
            monogram = "EE",
            brandColorHex = "#6D28D9",
            logoResId = R.drawable.ic_logo_prop_equity_edge,
            logoBackgroundColorHex = "#34D868"
        ),
        PropFirmInfo(
            code = "FUNDED_TRADER_EN",
            displayNameResId = R.string.prop_firm_name_funded_trader,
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
        defaultFirms.associateBy { it.code.uppercase() }

    fun fromSenderEmail(email: String): PropFirmInfo? =
        fromSenderDomain(email.substringAfterLast('@', ""))

    /** Resolve an exact or sub-domain sender host, case-insensitively. */
    fun fromSenderDomain(senderDomain: String): PropFirmInfo? {
        val domain = senderDomain.substringAfterLast('@', senderDomain)
            .substringBefore('>')
            .trim()
            .trimStart('@', '.')
            .trimEnd('.')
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

    fun fromCode(code: String): PropFirmInfo? = byCode[code.trim().uppercase()]

    @StringRes
    fun displayNameResId(firmId: String): Int =
        fromCode(firmId)?.displayNameResId ?: R.string.prop_firm_unknown_name

    @DrawableRes
    fun logoResIdForFirmId(firmId: String): Int? = fromCode(firmId)?.logoResId

    @DrawableRes
    fun logoResIdForSenderDomain(senderDomain: String): Int? =
        fromSenderDomain(senderDomain)?.logoResId

    @DrawableRes
    fun logoResIdForSenderEmail(senderEmail: String): Int? =
        fromSenderEmail(senderEmail)?.logoResId

    fun all(): List<PropFirmInfo> = defaultFirms
}
