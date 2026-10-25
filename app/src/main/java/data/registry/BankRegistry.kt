package com.gebetabirr.ethiopia.data.registry

import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankCategory
import com.gebetabirr.ethiopia.domain.model.BankInfo

object BankRegistry {

    const val TELEBIRR_CODE = "TELEBIRR"
    private const val TELEBIRR_SMS_SHORT_CODE = "127"
    private const val ETHIO_TELECOM_PACKAGE_SHORT_CODE = "994"

    val allBanks: List<BankInfo> = listOf(
        BankInfo("CBE", "Commercial Bank of Ethiopia", BankCategory.BANK,
            R.drawable.ic_logo_cbe, "#B78B4D",
            listOf("CBE", "8397", "2020")),
        BankInfo("BOA", "Bank of Abyssinia", BankCategory.BANK,
            R.drawable.ic_logo_boa, "#E6AD10",
            listOf("BOA", "BankOfAbyssinia", "Abyssinia")),
        BankInfo("AWASH", "Awash Bank", BankCategory.BANK,
            R.drawable.ic_logo_awash, "#F58220",
            listOf("AwashBank", "Awash")),
        BankInfo("DASHEN", "Dashen Bank", BankCategory.BANK,
            R.drawable.ic_logo_dashen, "#152D64",
            listOf("DashenBank", "Dashen")),
        BankInfo("COOP", "Cooperative Bank of Oromia", BankCategory.BANK,
            R.drawable.ic_logo_coop, "#00AEEF",
            listOf("Coopbank", "Coop", "CBO")),
        BankInfo("HIBRET", "Hibret Bank", BankCategory.BANK,
            R.drawable.ic_logo_hibret, "#00A89A",
            listOf("HibretBank", "Hibret", "UnitedBank")),
        BankInfo("ZEMEN", "Zemen Bank", BankCategory.BANK,
            R.drawable.ic_logo_zemen, "#D7194B",
            listOf("Zemen", "ZemenBank")),
        BankInfo("NIB", "Nib International Bank", BankCategory.BANK,
            R.drawable.ic_logo_nib, "#AB6B2B",
            listOf("NibBank", "NIB")),
        BankInfo("WEGAGEN", "Wegagen Bank", BankCategory.BANK,
            R.drawable.ic_logo_wegagen, "#F26522",
            listOf("Wegagen", "WegagenBank")),
        BankInfo("OROMIA", "Oromia Bank", BankCategory.BANK,
            R.drawable.ic_logo_oromia, "#4F9D3A",
            listOf("OromiaBank", "Oromia")),
        BankInfo("ABAY", "Abay Bank", BankCategory.BANK,
            R.drawable.ic_logo_abay, "#1C6570",
            listOf("AbayBank", "Abay")),
        BankInfo("AMHARA", "Amhara Bank", BankCategory.BANK,
            R.drawable.ic_logo_amhara, "#F6C700",
            listOf("AmharaBank", "Amhara")),
        BankInfo("ENAT", "Enat Bank", BankCategory.BANK,
            R.drawable.ic_logo_enat, "#C31B4D",
            listOf("EnatBank", "Enat")),
        BankInfo("BUNNA", "Bunna Bank", BankCategory.BANK,
            R.drawable.ic_logo_bunna, "#57251E",
            listOf("BunnaBank", "Bunna")),
        BankInfo("BERHAN", "Berhan Bank", BankCategory.BANK,
            R.drawable.ic_logo_berhan, "#E2AD27",
            listOf("BerhanBank", "Berhan")),
        BankInfo("ANBESSA", "Lion International Bank", BankCategory.BANK,
            R.drawable.ic_logo_anbessa, "#252525",
            listOf("Anbessa", "LionBank")),
        BankInfo("SIINQEE", "Siinqee Bank", BankCategory.BANK,
            R.drawable.ic_logo_siinqee, "#78AA42",
            listOf("Siinqee", "SiinqeeBank")),
        BankInfo("TSEHAY", "Tsehay Bank", BankCategory.BANK,
            R.drawable.ic_logo_tsehay, "#E7B80A",
            listOf("TsehayBank", "Tsehay")),
        BankInfo("AHADU", "Ahadu Bank", BankCategory.BANK,
            R.drawable.ic_logo_ahadu, "#9E1B45",
            listOf("Ahadu", "AhaduBank")),
        BankInfo("HIJRA", "Hijra Bank", BankCategory.BANK,
            R.drawable.ic_logo_hijra, "#1267B1",
            listOf("Hijra", "HijraBank")),
        BankInfo("ZAMZAM", "ZamZam Bank", BankCategory.BANK,
            R.drawable.ic_logo_zamzam, "#008478",
            listOf("ZamZam", "ZamZamBank")),
        BankInfo("GLOBAL", "Global Bank Ethiopia", BankCategory.BANK,
            R.drawable.ic_logo_global, "#327C43",
            listOf("GlobalBank", "Global")),
        BankInfo("ADDIS", "Addis International Bank", BankCategory.BANK,
            R.drawable.ic_logo_addis, "#E2B700",
            listOf("AddisBank", "Addis")),
        BankInfo("GADAA", "Gadaa Bank", BankCategory.BANK,
            R.drawable.ic_logo_gadaa, "#D62828",
            listOf("Gadaa", "GadaaBank")),
        BankInfo("GOH", "Goh Betoch Bank", BankCategory.BANK,
            R.drawable.ic_logo_goh, "#B39B64",
            listOf("GohBank", "Goh")),
        BankInfo(TELEBIRR_CODE, "telebirr", BankCategory.WALLET,
            R.drawable.ic_logo_telebirr, "#166EAD",
            listOf("telebirr", TELEBIRR_SMS_SHORT_CODE)),
        BankInfo("MPESA", "M-PESA", BankCategory.WALLET,
            R.drawable.ic_logo_mpesa, "#43B02A",
            listOf("M-PESA", "MPESA", "Safaricom")),
        BankInfo("CBEBIRR", "CBE Birr", BankCategory.WALLET,
            R.drawable.ic_logo_cbebirr, "#8D2B80",
            listOf("CBEBirr", "CBE Birr")),
        BankInfo("AMOLE", "Amole", BankCategory.WALLET,
            R.drawable.ic_logo_amole, "#0054A6",
            listOf("Amole", "AmoleWallet")),
        BankInfo("KACHA", "Kacha", BankCategory.WALLET,
            R.drawable.ic_logo_kacha, "#F7941D",
            listOf("Kacha", "KachaWallet")),
        BankInfo("HELLOCASH", "HelloCash", BankCategory.WALLET,
            R.drawable.ic_logo_hellocash, "#F2B82C",
            listOf("HelloCash", "HelloCashET"))
    )

    private val senderMap: Map<String, BankInfo> by lazy {
        val map = mutableMapOf<String, BankInfo>()
        for (bank in allBanks) {
            for (sender in bank.senderIds) {
                map[sender.lowercase()] = bank
            }
        }
        map
    }

    private val numericSenderIds: Set<String> by lazy {
        senderMap.keys.filter { key -> key.all(Char::isDigit) }.toSet()
    }

    /** Ethio telecom's 994 short code sends package and service announcements, not wallet alerts. */
    fun shouldIgnoreSmsSender(sender: String): Boolean {
        val clean = sender.trim()
        if (clean == ETHIO_TELECOM_PACKAGE_SHORT_CODE) return true

        // Some Android/carrier combinations include Ethiopia's country prefix in the address.
        val digits = clean.filter(Char::isDigit)
        return digits == "251$ETHIO_TELECOM_PACKAGE_SHORT_CODE" ||
            digits == "00251$ETHIO_TELECOM_PACKAGE_SHORT_CODE"
    }

    fun findBySender(sender: String): BankInfo? {
        val clean = sender.trim().lowercase()
        senderMap[clean]?.let { return it }

        // Numeric SMS headers can arrive as short codes (Telebirr: 127) or with
        // Ethiopia's country code prefixed (for example, +251127). Match those
        // as complete IDs so an unrelated long number containing "127" doesn't
        // get mistaken for a Telebirr sender.
        val digits = clean.filter(Char::isDigit)
        val withoutInternationalPrefix = digits.removePrefix("00").removePrefix("251")
        if (withoutInternationalPrefix in numericSenderIds) {
            senderMap[withoutInternationalPrefix]?.let { return it }
        }
        if (digits in numericSenderIds) {
            senderMap[digits]?.let { return it }
        }

        // Longest text match wins: "cbebirr" must not be captured by the shorter "cbe" alias.
        return senderMap.entries
            .filter { (key, _) -> key.any(Char::isLetter) && clean.contains(key) }
            .maxByOrNull { it.key.length }
            ?.value
    }

    fun findByCode(code: String): BankInfo? {
        return allBanks.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }

    val walletCodes: Set<String> = allBanks
        .filter { it.category == BankCategory.WALLET }
        .map { it.code }
        .toSet()
}