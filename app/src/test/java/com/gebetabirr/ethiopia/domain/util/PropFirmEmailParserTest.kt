package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import com.gebetabirr.ethiopia.domain.model.PropFirmMetricType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PropFirmEmailParserTest {

    @Test
    fun parsesExplicitAccountChallengeAndRiskMetrics() {
        val metrics = PropFirmEmailParser.parse(
            ExchangeEmail(
                sender = "FTMO Reports <updates@ftmo.com>",
                subject = "FTMO account performance report",
                body = """
                    Account Number: 91234567
                    Current Balance: ${'$'}100,000.00
                    Equity: USD 101,250.00
                    Profit/Loss: +1,250.00 USD
                    Payout: ${'$'}500.00
                    Challenge Phase: Phase 2
                    Challenge Progress: 50%
                    Profit Target: 10%
                    Trading Days: 5/10
                    Minimum Trading Days: 4
                    Max Daily Loss: 5%
                    Max Overall Loss: 10%
                    Current Drawdown: 1.25%
                    Remaining Loss Room: 8.75%
                """.trimIndent(),
                receivedAtEpochMs = 1234L
            )
        )

        assertEquals(
            mapOf(
                PropFirmMetricType.BALANCE to "\$100,000.00",
                PropFirmMetricType.EQUITY to "USD 101,250.00",
                PropFirmMetricType.PROFIT_LOSS to "+1,250.00 USD",
                PropFirmMetricType.PAYOUT to "\$500.00",
                PropFirmMetricType.CHALLENGE_STAGE to "Phase 2",
                PropFirmMetricType.CHALLENGE_PROGRESS to "50%",
                PropFirmMetricType.PROFIT_TARGET to "10%",
                PropFirmMetricType.TRADING_DAYS to "5/10",
                PropFirmMetricType.MINIMUM_TRADING_DAYS to "4",
                PropFirmMetricType.DAILY_LOSS_LIMIT to "5%",
                PropFirmMetricType.OVERALL_LOSS_LIMIT to "10%",
                PropFirmMetricType.CURRENT_DRAWDOWN to "1.25%",
                PropFirmMetricType.REMAINING_LOSS_ROOM to "8.75%"
            ),
            metrics.associate { it.type to it.value }
        )
        assertTrue(metrics.all { it.firmCode == "ftmo" && it.asOfEpochMs == 1234L })
        assertTrue(metrics.all { it.accountLabel == "•••• 4567" })
        assertTrue(metrics.all { it.accountKey.length == 24 })
    }

    @Test
    fun recognizesAllRequestedFirmNames() {
        val emails = listOf(
            "FTMO <notice@ftmo.com>" to "FTMO",
            "FundedNext <notice@fundednext.com>" to "FundedNext",
            "Topstep <notice@topstep.com>" to "Topstep",
            "The5ers <notice@the5ers.com>" to "The5ers",
            "Funding Pips <notice@fundingpips.com>" to "Funding Pips",
            "Maven Trading <notice@maventrading.com>" to "Maven Trading",
            "Equity Edge <notice@equityedge.io>" to "Equity Edge"
        )

        emails.forEach { (sender, subject) ->
            val result = PropFirmEmailParser.parse(
                ExchangeEmail(sender, "$subject account report", "Balance: \$10,000", 99L)
            )
            assertEquals("$sender should be recognized", 1, result.size)
        }
    }

    @Test
    fun ignoresUnrelatedEmailsAndUnlabelledTradeAmounts() {
        val unrelated = PropFirmEmailParser.parse(
            ExchangeEmail(
                sender = "notifications@example.com",
                subject = "Account balance",
                body = "Balance: \$12,000",
                receivedAtEpochMs = 10L
            )
        )
        val unlabeled = PropFirmEmailParser.parse(
            ExchangeEmail(
                sender = "FTMO <notice@ftmo.com>",
                subject = "Trade closed",
                body = "EURUSD trade amount: \$500. Deposit amount: \$1,000.",
                receivedAtEpochMs = 11L
            )
        )
        val ambiguousFirm = PropFirmEmailParser.parse(
            ExchangeEmail(
                sender = "notifications@example.com",
                subject = "Trading account report",
                body = "FTMO and Topstep account report. Balance: \$20,000.",
                receivedAtEpochMs = 12L
            )
        )

        assertTrue(unrelated.isEmpty())
        assertTrue(unlabeled.isEmpty())
        assertTrue(ambiguousFirm.isEmpty())
    }

    @Test
    fun doesNotTreatStartingBalanceOrProfitTargetAsCurrentMetrics() {
        val metrics = PropFirmEmailParser.parse(
            ExchangeEmail(
                sender = "Topstep <notice@topstep.com>",
                subject = "Account report",
                body = "Starting Balance: \$50,000\nProfit Target: 10%\nCurrent Equity: \$52,000",
                receivedAtEpochMs = 12L
            )
        )

        assertFalse(metrics.any { it.type == PropFirmMetricType.BALANCE })
        assertFalse(metrics.any { it.type == PropFirmMetricType.PROFIT_LOSS })
        assertEquals("\$52,000", metrics.single { it.type == PropFirmMetricType.EQUITY }.value)
    }

    @Test
    fun requiresAnExplicitOverallLossLimitLabel() {
        val metrics = PropFirmEmailParser.parse(
            ExchangeEmail(
                "Topstep <notice@topstep.com>",
                "Account report",
                "Overall Loss: 2%\nMax Overall Loss: 10%",
                13L
            )
        )

        assertEquals("10%", metrics.single { it.type == PropFirmMetricType.OVERALL_LOSS_LIMIT }.value)
    }

    @Test
    fun keepsEmailsWithoutAccountIdsSeparateInsteadOfCombiningAccounts() {
        val first = PropFirmEmailParser.parse(
            ExchangeEmail("FTMO <notice@ftmo.com>", "Account report", "Balance: \$10,000", 20L)
        ).single()
        val second = PropFirmEmailParser.parse(
            ExchangeEmail("FTMO <notice@ftmo.com>", "Account report", "Balance: \$10,000", 21L)
        ).single()

        assertEquals("", first.accountLabel)
        assertNotEquals(first.accountKey, second.accountKey)
    }
}
