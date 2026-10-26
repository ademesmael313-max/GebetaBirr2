package com.gebetabirr.ethiopia.data.crypto

/**
 * Credentials for read-only exchange APIs. For Coinbase, apiSecret contains the CDP EC private
 * key PEM; for the other supported exchanges it contains the API secret.
 */
data class CryptoApiCredentials(
    val apiKey: String,
    val apiSecret: String,
    val passphrase: String? = null
)
