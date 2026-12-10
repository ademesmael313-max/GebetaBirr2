package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PropFirmAnalyticsTest {

    private val day = 24L * 60L * 60L * 1000L
    private val base = 1_700_000_000_000L

    private fun account(
        id: Long,
        firm: String,
        ref: String? = "ref$id",
        phase: PropFirmPhase = PropFirmPhase.FUNDED,
        status: PropFirmAccountStatus = PropFirmAccountStatus.PASSED,
        lastEventAt: Long = base
    ) = PropFirmAccount(
        id = id,
        firmCode = firm,
        accountRef = ref,
        program = null,
        phase = phase,
        status = status,
        breachRule = null,
        sizeUsd = null,
        openedAt = base,
        lastEventAt = lastEventAt
    )

    private fun payment(
        id: Long,
        firm: String,
        kind: PropFirmPaymentKind,
        amount: Double?,
        at: Long = base,
        ref: String? = "ref1",
        unconfirmed: Boolean = false
    ) = PropFirmPayment(
        id = id,
        firmCode = firm,
        accountRef = ref,
        kind = kind,
        amountUsd = amount,
        occurredAt = at,
        description = "test",
        sourceSubject = "test",
        sourceEmailKey = "key$id",
        amountUnconfirmed = unconfirmed
    )

    // ---------------------------------------------------------------- breakeven

    @Test
    fun `net result counts spend against confirmed payouts`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 540.0),
                payment(2, "FTMO", PropFirmPaymentKind.PAYOUT, 3_600.0)
            )
        )

        assertEquals(3_060.0, insights.netUsd, 0.01)
        assertTrue(insights.isProfit)
    }

    @Test
    fun `unconfirmed payouts never flatter the result`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 540.0),
                payment(2, "FTMO", PropFirmPaymentKind.PAYOUT, 9_999.0, unconfirmed = true)
            )
        )

        assertEquals(-540.0, insights.netUsd, 0.01)
        assertFalse(insights.isProfit)
    }

    @Test
    fun `resets count as money spent`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 100.0),
                payment(2, "FTMO", PropFirmPaymentKind.RESET, 60.0)
            )
        )

        assertEquals(-160.0, insights.netUsd, 0.01)
    }

    @Test
    fun `purchases with no stated price do not invent a number`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, null),
                payment(2, "FTMO", PropFirmPaymentKind.PURCHASE, 100.0)
            )
        )

        assertEquals(-100.0, insights.netUsd, 0.01)
        // both purchases bought an account even though only one stated a price
        assertEquals(2, insights.firms.single().accountsBought)
    }

    // ---------------------------------------------------------------- per firm

    @Test
    fun `firms are ranked by net result`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 500.0),
                payment(2, "FTMO", PropFirmPaymentKind.PAYOUT, 2_000.0),
                payment(3, "FUNDINGPIPS", PropFirmPaymentKind.PURCHASE, 1_780.0)
            )
        )

        assertEquals(listOf("FTMO", "FUNDINGPIPS"), insights.firms.map { it.firmCode })
        assertEquals(1_500.0, insights.firms.first().netUsd, 0.01)
        assertEquals(-1_780.0, insights.firms.last().netUsd, 0.01)
    }

    @Test
    fun `loss firms are the ones that took money and paid nothing`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FUNDINGPIPS", PropFirmPaymentKind.PURCHASE, 1_780.0),
                payment(2, "MENT_FUNDING", PropFirmPaymentKind.PURCHASE, 300.0),
                payment(3, "FTMO", PropFirmPaymentKind.PURCHASE, 500.0),
                payment(4, "FTMO", PropFirmPaymentKind.PAYOUT, 900.0)
            )
        )

        assertEquals(listOf("FUNDINGPIPS", "MENT_FUNDING"), insights.lossFirms.map { it.firmCode })
        assertEquals("FUNDINGPIPS", insights.worstFirm?.firmCode)
        // A firm that paid something is never a "loss firm", even if it is still down overall.
        assertFalse(insights.lossFirms.any { it.firmCode == "FTMO" })
    }

    @Test
    fun `cost per funded account divides spend by accounts that reached funding`() {
        val insights = PropFirmAnalytics.insights(
            accounts = listOf(
                account(1, "FTMO", phase = PropFirmPhase.FUNDED),
                account(2, "FTMO", phase = PropFirmPhase.PHASE_1,
                    status = PropFirmAccountStatus.BREACHED)
            ),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 1_000.0)
            )
        )

        // $1,000 spent, only one account ever funded.
        assertEquals(1_000.0, insights.costPerFundedAccount ?: 0.0, 0.01)
        assertEquals(1, insights.firms.single().accountsFunded)
        assertEquals(0.5, insights.firms.single().passRate ?: 0.0, 0.001)
    }

    @Test
    fun `cost per funded account is null when nothing ever funded`() {
        val insights = PropFirmAnalytics.insights(
            accounts = listOf(
                account(1, "FTMO", phase = PropFirmPhase.PHASE_1,
                    status = PropFirmAccountStatus.BREACHED)
            ),
            payments = listOf(payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 500.0))
        )

        assertNull(insights.costPerFundedAccount)
    }

    @Test
    fun `accounts still running are reported separately from lost money`() {
        val insights = PropFirmAnalytics.insights(
            accounts = listOf(
                account(1, "FTMO", status = PropFirmAccountStatus.IN_PROGRESS,
                    phase = PropFirmPhase.PHASE_1),
                account(2, "FTMO", status = PropFirmAccountStatus.PASSED)
            ),
            payments = emptyList()
        )

        assertEquals(1, insights.accountsInPlay)
    }

    @Test
    fun `best payout is reported with the firm that paid it`() {
        val insights = PropFirmAnalytics.insights(
            accounts = emptyList(),
            payments = listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PAYOUT, 800.0),
                payment(2, "E8_MARKETS", PropFirmPaymentKind.PAYOUT, 5_000.0)
            )
        )

        assertEquals(5_000.0, insights.bestPayoutUsd ?: 0.0, 0.01)
        assertEquals("E8_MARKETS", insights.bestPayoutFirm)
    }

    // ---------------------------------------------------------------- equity curve

    @Test
    fun `equity curve walks spend down and payouts up in date order`() {
        val curve = PropFirmAnalytics.equityCurve(
            listOf(
                payment(2, "FTMO", PropFirmPaymentKind.PAYOUT, 1_500.0, at = base + 3 * day),
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 500.0, at = base)
            )
        )

        assertEquals(2, curve.size)
        assertEquals(-500.0, curve[0].cumulativeUsd, 0.01)
        assertEquals(1_000.0, curve[1].cumulativeUsd, 0.01)
    }

    @Test
    fun `equity curve ignores unconfirmed payouts and unknown amounts`() {
        val curve = PropFirmAnalytics.equityCurve(
            listOf(
                payment(1, "FTMO", PropFirmPaymentKind.PURCHASE, 500.0, at = base),
                payment(2, "FTMO", PropFirmPaymentKind.PAYOUT, 9_999.0,
                    at = base + day, unconfirmed = true),
                payment(3, "FTMO", PropFirmPaymentKind.PURCHASE, null, at = base + 2 * day)
            )
        )

        assertEquals(1, curve.size)
        assertEquals(-500.0, curve.single().cumulativeUsd, 0.01)
    }

    // ---------------------------------------------------------------- payout windows

    @Test
    fun `funded account inside its cycle is waiting`() {
        val now = base + 5 * day
        val windows = PropFirmAnalytics.payoutWindows(
            accounts = listOf(account(1, "EQUITY_EDGE", lastEventAt = base)),
            payments = emptyList(),
            now = now
        )

        val window = windows.single()
        assertEquals(PayoutStanding.WAITING, window.standing)
        assertEquals(9, window.daysUntilEligible)
    }

    @Test
    fun `funded account past its cycle is eligible`() {
        val now = base + 20 * day
        val window = PropFirmAnalytics.payoutWindows(
            accounts = listOf(account(1, "EQUITY_EDGE", lastEventAt = base)),
            payments = emptyList(),
            now = now
        ).single()

        assertEquals(PayoutStanding.ELIGIBLE, window.standing)
        assertNotNull(window.expectedArrivalAt)
    }

    @Test
    fun `a payout resets the cycle clock`() {
        // The first payout happened 3 days ago, so the next 14-day window is 11 days out.
        val now = base + 3 * day
        val window = PropFirmAnalytics.payoutWindows(
            accounts = listOf(account(1, "EQUITY_EDGE", lastEventAt = base)),
            payments = listOf(
                payment(1, "EQUITY_EDGE", PropFirmPaymentKind.PAYOUT, 900.0, at = base)
            ),
            now = now
        ).single()

        assertEquals(PayoutStanding.WAITING, window.standing)
        assertEquals(11, window.daysUntilEligible)
    }

    @Test
    fun `on demand firms are eligible as soon as funded`() {
        val window = PropFirmAnalytics.payoutWindows(
            accounts = listOf(account(1, "FUNDINGPIPS", lastEventAt = base)),
            payments = emptyList(),
            now = base
        ).single()

        assertEquals(PayoutStanding.ELIGIBLE, window.standing)
    }

    @Test
    fun `accounts that are not funded or are breached get no payout window`() {
        val windows = PropFirmAnalytics.payoutWindows(
            accounts = listOf(
                account(1, "FTMO", phase = PropFirmPhase.PHASE_1,
                    status = PropFirmAccountStatus.IN_PROGRESS),
                account(2, "FTMO", status = PropFirmAccountStatus.BREACHED)
            ),
            payments = emptyList(),
            now = base
        )

        assertTrue(windows.isEmpty())
    }
}
