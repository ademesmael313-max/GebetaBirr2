package com.gebetabirr.ethiopia.domain.model

import java.util.Locale

enum class CryptoExchange(
    val code: String,
    val displayName: String,
    val emailDomain: String
) {
    BINANCE("binance", "Binance", "binance.com"),
    COINBASE("coinbase", "Coinbase", "coinbase.com"),
    KRAKEN("kraken", "Kraken", "kraken.com"),
    BYBIT("bybit", "Bybit", "bybit.com"),
    OKX("okx", "OKX", "okx.com");

    companion object {
        /** Accept the provider's domain and its subdomains, but reject lookalike domains. */
        fun fromSender(sender: String): CryptoExchange? {
            val lower = sender.lowercase(Locale.ROOT)
            val address = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
                .find(lower)?.value
                ?: Regex("<([^>]+)>").find(lower)?.groupValues?.getOrNull(1)
                ?: lower.trim()
            val domain = address.substringAfterLast('@', "").trimEnd('>', ')', ']', ' ', '\t', '\n')
            return entries.firstOrNull { provider ->
                domain == provider.emailDomain || domain.endsWith(".${provider.emailDomain}")
            }
        }
    }
}
