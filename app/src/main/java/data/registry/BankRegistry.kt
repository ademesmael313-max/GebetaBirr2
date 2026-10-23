package com.gebetabirr.ethiopia.data.registry

import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankCategory
import com.gebetabirr.ethiopia.domain.model.BankInfo

object BankRegistry {

    const val TELEBIRR_CODE = "TELEBIRR"
    private const val TELEBIRR_SMS_SHORT_CODE = "127"

    val allBanks: List<BankInfo> = listOf(
        BankInfo("CBE", "Commercial Bank of Ethiopia", BankCategory.BANK,
            R.drawable.ic_logo_cbe, "#6A1B9A",
            listOf("CBE", "8397", "2020")),
        BankInfo("BOA", "Bank of Abyssinia", BankCategory.BANK,
            R.drawable.ic_logo_boa, "#FDB913",
            listOf("BOA", "BankOfAbyssinia", "Abyssinia")),
        BankInfo("AWASH", "Awash Bank", BankCategory.BANK,
            R.drawable.ic_logo_awash, "#003366",
            listOf("AwashBank", "Awash")),
        BankInfo("DASHEN", "Dashen Bank", BankCategory.BANK,
            R.drawable.ic_logo_dashen, "#002B5C",
            listOf("DashenBank", "Dashen")),
        BankInfo("COOP", "Cooperative Bank of Oromia", BankCategory.BANK,
            R.drawable.ic_logo_coop, "#00AEEF",
            listOf("Coopbank", "Coop", "CBO")),
        BankInfo("HIBRET", "Hibret Bank", BankCategory.BANK,
            R.drawable.ic_logo_hibret, "#008B8B",
            listOf("HibretBank", "Hibret", "UnitedBank")),
        BankInfo("ZEMEN", "Zemen Bank", BankCategory.BANK,
            R.drawable.ic_logo_zemen, "#D32F2F",
            listOf("Zemen", "ZemenBank")),
        BankInfo("NIB", "Nib International Bank", BankCategory.BANK,
            R.drawable.ic_logo_nib, "#F5A623",
            listOf("NibBank", "NIB")),
        BankInfo("WEGAGEN", "Wegagen Bank", BankCategory.BANK,
            R.drawable.ic_logo_wegagen, "#F26522",
            listOf("Wegagen", "WegagenBank")),
        BankInfo("OROMIA", "Oromia Bank", BankCategory.BANK,
            R.drawable.ic_logo_oromia, "#008751",
            listOf("OromiaBank", "Oromia")),
        BankInfo("ABAY", "Abay Bank", BankCategory.BANK,
            R.drawable.ic_logo_abay, "#0066B3",
            listOf("AbayBank", "Abay")),
        BankInfo("AMHARA", "Amhara Bank", BankCategory.BANK,
            R.drawable.ic_logo_amhara, "#FFCC00",
            listOf("AmharaBank", "Amhara")),
        BankInfo("ENAT", "Enat Bank", BankCategory.BANK,
            R.drawable.ic_logo_enat, "#800020",
            listOf("EnatBank", "Enat")),
        BankInfo("BUNNA", "Bunna Bank", BankCategory.BANK,
            R.drawable.ic_logo_bunna, "#4E2A14",
            listOf("BunnaBank", "Bunna")),
        BankInfo("BERHAN", "Berhan Bank", BankCategory.BANK,
            R.drawable.ic_logo_berhan, "#FDB813",
            listOf("BerhanBank", "Berhan")),
        BankInfo("ANBESSA", "Lion International Bank", BankCategory.BANK,
            R.drawable.ic_logo_anbessa, "#007A33",
            listOf("Anbessa", "LionBank")),
        BankInfo("SIINQEE", "Siinqee Bank", BankCategory.BANK,
            R.drawable.ic_logo_siinqee, "#C8102E",
            listOf("Siinqee", "SiinqeeBank")),
        BankInfo("TSEHAY", "Tsehay Bank", BankCategory.BANK,
            R.drawable.ic_logo_tsehay, "#F58220",
            listOf("TsehayBank", "Tsehay")),
        BankInfo("AHADU", "Ahadu Bank", BankCategory.BANK,
            R.drawable.ic_logo_ahadu, "#9E1B32",
            listOf("Ahadu", "AhaduBank")),
        BankInfo("HIJRA", "Hijra Bank", BankCategory.BANK,
            R.drawable.ic_logo_hijra, "#00965E",
            listOf("Hijra", "HijraBank")),
        BankInfo("ZAMZAM", "ZamZam Bank", BankCategory.BANK,
            R.drawable.ic_logo_zamzam, "#008060",
            listOf("ZamZam", "ZamZamBank")),
        BankInfo("GLOBAL", "Global Bank Ethiopia", BankCategory.BANK,
            R.drawable.ic_logo_global, "#0054A6",
            listOf("GlobalBank", "Global")),
        BankInfo("ADDIS", "Addis International Bank", BankCategory.BANK,
            R.drawable.ic_logo_addis, "#0072BC",
            listOf("AddisBank", "Addis")),
        BankInfo("GADAA", "Gadaa Bank", BankCategory.BANK,
            R.drawable.ic_logo_gadaa, "#D62828",
            listOf("Gadaa", "GadaaBank")),
        BankInfo("GOH", "Goh Betoch Bank", BankCategory.BANK,
            R.drawable.ic_logo_goh, "#D9531E",
            listOf("GohBank", "Goh")),
        BankInfo(TELEBIRR_CODE, "telebirr", BankCategory.WALLET,
            R.drawable.ic_logo_telebirr, "#00AEEF",
            listOf("telebirr", TELEBIRR_SMS_SHORT_CODE, "994")),
        BankInfo("MPESA", "M-PESA", BankCategory.WALLET,
            R.drawable.ic_logo_mpesa, "#43B02A",
            listOf("M-PESA", "MPESA", "Safaricom")),
        BankInfo("CBEBIRR", "CBE Birr", BankCategory.WALLET,
            R.drawable.ic_logo_cbebirr, "#7B1FA2",
            listOf("CBEBirr", "CBE Birr")),
        BankInfo("AMOLE", "Amole", BankCategory.WALLET,
            R.drawable.ic_logo_amole, "#0054A6",
            listOf("Amole", "AmoleWallet")),
        BankInfo("KACHA", "Kacha", BankCategory.WALLET,
            R.drawable.ic_logo_kacha, "#FF6B00",
            listOf("Kacha", "KachaWallet")),
        BankInfo("HELLOCASH", "HelloCash", BankCategory.WALLET,
            R.drawable.ic_logo_hellocash, "#FF6600",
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