package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.domain.model.MobileBalanceKind
import com.gebetabirr.ethiopia.domain.model.MobileBalanceUnit
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileBalanceParserTest {
    private val parser = MobileBalanceParser()

    @Test
    fun usesCarrierBalanceCheckCodes() {
        assertEquals("*804#", MobileNetwork.ETHIO_TELECOM.ussdCode)
        assertEquals("*704#", MobileNetwork.SAFARICOM.ussdCode)
    }

    @Test
    fun parsesAirtimeAndBundleBalancesFromEthioTelecomUssd() {
        val snapshot = parser.parseUssd(
            network = MobileNetwork.ETHIO_TELECOM,
            response = "Main balance: ETB 23.75\n" +
                "Data remaining: 1.5 GB\n" +
                "Voice remaining: 42 minutes\n" +
                "SMS remaining: 9 SMS\n" +
                "Bonus balance: 5.00 Birr",
            timestamp = 123L
        )

        assertNotNull(snapshot)
        assertEquals(MobileNetwork.ETHIO_TELECOM, snapshot?.network)
        assertEquals(123L, snapshot?.updatedAtEpochMs ?: 0L)
        assertMetric(snapshot, MobileBalanceKind.AIRTIME, 23.75, MobileBalanceUnit.ETB)
        assertMetric(snapshot, MobileBalanceKind.DATA, 1.5, MobileBalanceUnit.GB)
        assertMetric(snapshot, MobileBalanceKind.VOICE, 42.0, MobileBalanceUnit.MINUTES)
        assertMetric(snapshot, MobileBalanceKind.SMS, 9.0, MobileBalanceUnit.SMS)
        assertMetric(snapshot, MobileBalanceKind.BONUS, 5.0, MobileBalanceUnit.ETB)
    }

    @Test
    fun parsesOnlyMatchingSafaricomBalanceSms() {
        val snapshot = parser.parseSms(
            sender = "Safaricom",
            body = "Your airtime balance is 10.50 Birr. Data remaining: 750 MB",
            timestamp = 456L
        )

        assertNotNull(snapshot)
        assertEquals(MobileNetwork.SAFARICOM, snapshot?.network)
        assertMetric(snapshot, MobileBalanceKind.AIRTIME, 10.5, MobileBalanceUnit.ETB)
        assertMetric(snapshot, MobileBalanceKind.DATA, 750.0, MobileBalanceUnit.MB)
    }

    @Test
    fun recognizesEthioTelecomShortCodeButIgnoresNonBalanceNotices() {
        assertNotNull(
            parser.parseSms("994", "Your main balance is 40.00 ETB", 789L)
        )
        assertNull(parser.parseSms("994", "Your data package expires tomorrow", 789L))
    }

    @Test
    fun doesNotTreatMobileMoneyWalletBalanceAsAirtime() {
        assertNull(
            parser.parseSms(
                sender = "Safaricom",
                body = "Your M-PESA wallet balance is ETB 500.00",
                timestamp = 987L
            )
        )
    }

    @Test
    fun keepsUnparsedSafaricomBalanceNoticesSeparateFromWalletBalanceMessages() {
        assertTrue(
            parser.isMobileServiceBalanceMessage(
                "Safaricom",
                "Your data balance is currently unavailable"
            )
        )
        assertFalse(
            parser.isMobileServiceBalanceMessage(
                "Safaricom",
                "Your M-PESA wallet balance is ETB 500.00"
            )
        )
    }

    @Test
    fun usesTheBalanceValueInsteadOfThePurchaseAmount() {
        val snapshot = parser.parseSms(
            sender = "Safaricom",
            body = "Your airtime purchase of ETB 10.00 succeeded. New balance: ETB 50.00",
            timestamp = 113L
        )

        assertMetric(snapshot, MobileBalanceKind.AIRTIME, 50.0, MobileBalanceUnit.ETB)
    }

    @Test
    fun ignoresUnrecognizedSendersAndPurchaseReceipts() {
        assertNull(
            parser.parseSms(
                sender = "Unknown",
                body = "Your airtime balance is ETB 10.00",
                timestamp = 111L
            )
        )
        assertNull(
            parser.parseSms(
                sender = "Safaricom",
                body = "Your airtime purchase of ETB 10.00 succeeded",
                timestamp = 112L
            )
        )
    }

    private fun assertMetric(
        snapshot: com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot?,
        kind: MobileBalanceKind,
        amount: Double,
        unit: MobileBalanceUnit
    ) {
        val metric = snapshot?.metrics?.firstOrNull { it.kind == kind }
        assertNotNull("Expected $kind metric", metric)
        assertEquals(amount, metric?.amount ?: Double.NaN, 0.001)
        assertEquals(unit, metric?.unit)
    }
}
