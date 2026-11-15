package com.gebetabirr.ethiopia.data.sms

/** Keeps carrier airtime/package notices out of the bank and mobile-wallet transaction feed. */
internal object CarrierBalanceSmsFilter {
    private val balanceCue = Regex(
        """(?i)(?:balance|bal\.?|remaining|left|ቀሪ|ሂሳብ)"""
    )
    private val providerCue = Regex(
        """(?i)(?:ethiotelecom|ethio\s+telecom|safaricom|(?:^|\D)994(?:\D|$)|(?:^|\D)251994(?:\D|$))"""
    )
    private val mobileMoneyCue = Regex(
        """(?i)\b(?:m[ -]?pesa|mpesa|telebirr|wallet|mobile\s+money)\b"""
    )
    private val carrierServiceCue = Regex(
        """(?i)(?:airtime|data|internet|voice|minutes?|mins?\b|sms|bundle|package|main\s+balance|current\s+balance|available\s+balance|ዳታ|ደቂቃ)"""
    )

    fun isServiceBalanceNotice(sender: String, body: String): Boolean {
        if (!balanceCue.containsMatchIn(body)) return false
        if (mobileMoneyCue.containsMatchIn(body)) return false

        val providerText = "$sender $body"
        if (!providerCue.containsMatchIn(providerText)) return false

        // Ethio Telecom's 994 balance replies are unambiguous; Safaricom is also used as an
        // M-PESA sender, so require an airtime/package keyword there before filtering it.
        val senderDigits = sender.filter(Char::isDigit)
        val isEthioTelecom = senderDigits == "994" || senderDigits == "251994" ||
            sender.contains("ethiotelecom", ignoreCase = true) ||
            sender.contains("ethio telecom", ignoreCase = true) ||
            body.contains("ethiotelecom", ignoreCase = true) ||
            body.contains("ethio telecom", ignoreCase = true)
        return isEthioTelecom || carrierServiceCue.containsMatchIn(body)
    }
}
