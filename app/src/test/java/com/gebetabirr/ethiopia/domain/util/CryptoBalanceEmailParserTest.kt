package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoBalanceEmailParserTest {

    @Test
    fun parsesExplicitBalanceRowsForSupportedExchange() {
        val results = CryptoBalanceEmailParser.parse(
            ExchangeEmail(
                sender = "Binance <no-reply@directmail.binance.com>",
                subject = "Your balance summary",
                body = """
                    Asset Balance
                    BTC 0.01500000
                    ETH available: 1.2500
                    125.000 USDT
                """.trimIndent(),
                receivedAtEpochMs = 1234L
            )
        )

        assertEquals(
            mapOf("BTC" to "0.015", "ETH" to "1.25", "USDT" to "125"),
            results.associate { it.asset to it.amount }
        )
        assertTrue(results.all { it.exchangeCode == "binance" && it.asOfEpochMs == 1234L })
    }

    @Test
    fun supportsHtmlAndKrakenXbtSymbol() {
        val results = CryptoBalanceEmailParser.parse(
            ExchangeEmail(
                sender = "support@mailer.kraken.com",
                subject = "Account portfolio",
                body = "<h1>Portfolio balance</h1><table><tr><td>XBT</td><td>0.025</td></tr></table>",
                receivedAtEpochMs = 456L
            )
        )

        assertEquals(listOf("BTC" to "0.025"), results.map { it.asset to it.amount })
        assertEquals("kraken", results.single().exchangeCode)
    }

    @Test
    fun ignoresTransactionEmailsWithoutBalanceContext() {
        val results = CryptoBalanceEmailParser.parse(
            ExchangeEmail(
                sender = "no-reply@coinbase.com",
                subject = "Your deposit was received",
                body = "Deposit amount: 0.5 BTC",
                receivedAtEpochMs = 789L
            )
        )

        assertTrue(results.isEmpty())
    }

    @Test
    fun rejectsLookalikeSenderDomains() {
        val results = CryptoBalanceEmailParser.parse(
            ExchangeEmail(
                sender = "notice@binance.com.attacker.example",
                subject = "Balance summary",
                body = "BTC 99.0",
                receivedAtEpochMs = 1L
            )
        )

        assertTrue(results.isEmpty())
    }

    @Test
    fun supportsAllRequestedExchangeDomains() {
        val senders = listOf(
            "notice@binance.com" to "binance",
            "notice@coinbase.com" to "coinbase",
            "notice@kraken.com" to "kraken",
            "notice@mail.bybit.com" to "bybit",
            "notice@okx.com" to "okx"
        )

        senders.forEach { (sender, exchangeCode) ->
            val parsed = CryptoBalanceEmailParser.parse(
                ExchangeEmail(sender, "Balance summary", "BTC 1.0", 10L)
            )
            assertEquals(exchangeCode, parsed.single().exchangeCode)
        }
    }
}
