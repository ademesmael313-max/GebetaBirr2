package com.gebetabirr.ethiopia.data.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierBalanceSmsFilterTest {
    @Test
    fun ignoresEthioTelecomAirtimeAndBundleBalanceNotices() {
        assertTrue(
            CarrierBalanceSmsFilter.isServiceBalanceNotice(
                sender = "994",
                body = "Ethio Telecom airtime balance: 23.75 ETB; data remaining: 1.5 GB"
            )
        )
    }

    @Test
    fun ignoresSafaricomPackageBalanceNotices() {
        assertTrue(
            CarrierBalanceSmsFilter.isServiceBalanceNotice(
                sender = "Safaricom",
                body = "Your data package balance remaining is 750 MB"
            )
        )
    }

    @Test
    fun doesNotFilterMobileMoneyBalanceOrTransactionSms() {
        assertFalse(
            CarrierBalanceSmsFilter.isServiceBalanceNotice(
                sender = "Safaricom",
                body = "M-PESA balance: 500 ETB after you received a transfer"
            )
        )
        assertFalse(
            CarrierBalanceSmsFilter.isServiceBalanceNotice(
                sender = "CBE",
                body = "Your balance is 500 ETB after a transfer"
            )
        )
    }
}
