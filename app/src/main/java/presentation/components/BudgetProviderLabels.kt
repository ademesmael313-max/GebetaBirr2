package com.gebetabirr.ethiopia.presentation.components

import androidx.annotation.StringRes
import com.gebetabirr.ethiopia.R
import java.util.Locale

@StringRes
internal fun budgetProviderNameResource(providerCode: String): Int =
    when (providerCode.uppercase(Locale.ROOT)) {
        "CBE" -> R.string.budget_provider_cbe
        "BOA" -> R.string.budget_provider_boa
        "AWASH" -> R.string.budget_provider_awash
        "DASHEN" -> R.string.budget_provider_dashen
        "COOP" -> R.string.budget_provider_coop
        "HIBRET" -> R.string.budget_provider_hibret
        "ZEMEN" -> R.string.budget_provider_zemen
        "NIB" -> R.string.budget_provider_nib
        "WEGAGEN" -> R.string.budget_provider_wegagen
        "OROMIA" -> R.string.budget_provider_oromia
        "ABAY" -> R.string.budget_provider_abay
        "AMHARA" -> R.string.budget_provider_amhara
        "ENAT" -> R.string.budget_provider_enat
        "BUNNA" -> R.string.budget_provider_bunna
        "BERHAN" -> R.string.budget_provider_berhan
        "ANBESSA" -> R.string.budget_provider_anbessa
        "SIINQEE" -> R.string.budget_provider_siinqee
        "TSEHAY" -> R.string.budget_provider_tsehay
        "AHADU" -> R.string.budget_provider_ahadu
        "HIJRA" -> R.string.budget_provider_hijra
        "ZAMZAM" -> R.string.budget_provider_zamzam
        "GLOBAL" -> R.string.budget_provider_global
        "ADDIS" -> R.string.budget_provider_addis
        "GADAA" -> R.string.budget_provider_gadaa
        "GOH" -> R.string.budget_provider_goh
        "TELEBIRR" -> R.string.budget_provider_telebirr
        "MPESA" -> R.string.budget_provider_mpesa
        "CBEBIRR" -> R.string.budget_provider_cbebirr
        "AMOLE" -> R.string.budget_provider_amole
        "KACHA" -> R.string.budget_provider_kacha
        "HELLOCASH" -> R.string.budget_provider_hellocash
        else -> R.string.budget_provider_other
    }
