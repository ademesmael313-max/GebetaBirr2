package com.gebetabirr.ethiopia.data.backup

import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import com.gebetabirr.ethiopia.data.local.entity.CustomTransactionTagEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmCertificateEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergePlannerTest {
    @Test
    fun `restoring the same backup twice plans no duplicate inserts`() {
        val incoming = backup()
        val firstPlan = BackupMergePlanner.plan(BackupPayload(), incoming)
        assertEquals(1, firstPlan.bankAccounts.size)
        assertEquals(1, firstPlan.transactions.size)
        assertEquals(1, firstPlan.customTags.size)
        assertEquals(1, firstPlan.pendingReviews.size)
        assertEquals(1, firstPlan.cryptoBalances.size)
        assertEquals(1, firstPlan.cryptoTransactions.size)
        assertEquals(1, firstPlan.propFirmAccounts.size)
        assertEquals(1, firstPlan.propFirmEvents.size)
        assertEquals(1, firstPlan.propFirmPayments.size)
        assertEquals(1, firstPlan.propFirmCertificates.size)

        val localAfterFirstRestore = BackupPayload(
            bankAccounts = firstPlan.bankAccounts.mapIndexed { index, row -> row.copy(id = index + 20L) },
            transactions = firstPlan.transactions.mapIndexed { index, row -> row.copy(id = index + 30L) },
            customTags = firstPlan.customTags,
            pendingReviews = firstPlan.pendingReviews.mapIndexed { index, row -> row.copy(id = index + 40L) },
            cryptoBalances = firstPlan.cryptoBalances,
            cryptoTransactions = firstPlan.cryptoTransactions,
            propFirmAccounts = firstPlan.propFirmAccounts.mapIndexed { index, row -> row.copy(id = index + 50L) },
            propFirmEvents = firstPlan.propFirmEvents.mapIndexed { index, row -> row.copy(id = index + 60L) },
            propFirmPayments = firstPlan.propFirmPayments.mapIndexed { index, row -> row.copy(id = index + 70L) },
            propFirmCertificates = firstPlan.propFirmCertificates.mapIndexed { index, row -> row.copy(id = index + 80L) }
        )
        val secondPlan = BackupMergePlanner.plan(localAfterFirstRestore, incoming)

        assertTrue(secondPlan.bankAccounts.isEmpty())
        assertTrue(secondPlan.transactions.isEmpty())
        assertTrue(secondPlan.customTags.isEmpty())
        assertTrue(secondPlan.pendingReviews.isEmpty())
        assertTrue(secondPlan.cryptoBalances.isEmpty())
        assertTrue(secondPlan.cryptoTransactions.isEmpty())
        assertTrue(secondPlan.propFirmAccounts.isEmpty())
        assertTrue(secondPlan.propFirmEvents.isEmpty())
        assertTrue(secondPlan.propFirmPayments.isEmpty())
        assertTrue(secondPlan.propFirmCertificates.isEmpty())
    }

    @Test
    fun `local transaction wins over an imported SMS conflict with a different id`() {
        val incoming = backup()
        val incomingTransaction = incoming.transactions.single()
        val localTransaction = incomingTransaction.copy(id = 999L, note = "Local edit")

        val plan = BackupMergePlanner.plan(
            local = BackupPayload(
                transactions = listOf(localTransaction),
                customTags = incoming.customTags
            ),
            incoming = incoming
        )

        assertTrue(plan.transactions.isEmpty())
    }

    @Test
    fun `custom tag identifier collision remaps imported transaction category`() {
        val existingTag = CustomTransactionTagEntity("same-id", "Existing")
        val incomingTag = CustomTransactionTagEntity("same-id", "Imported")
        val incoming = backup().copy(
            customTags = listOf(incomingTag),
            transactions = listOf(backup().transactions.single().copy(categoryId = "same-id"))
        )

        val plan = BackupMergePlanner.plan(
            local = BackupPayload(customTags = listOf(existingTag)),
            incoming = incoming
        )

        assertEquals(1, plan.customTags.size)
        assertTrue(plan.customTags.single().id != existingTag.id)
        assertEquals(plan.customTags.single().id, plan.transactions.single().categoryId)
    }

    private fun backup() = BackupPayload(
        bankAccounts = listOf(BankAccountEntity(1L, "CBE", "****1234", 12.5, 100L)),
        transactions = listOf(
            TransactionEntity(
                id = 2L,
                bankCode = "CBE",
                accountMask = "****1234",
                type = "DEBIT",
                amount = -3.5,
                description = "Groceries",
                timestamp = 101L,
                smsBody = "sms body",
                runningBalance = 9.0,
                categoryId = "tag-food"
            )
        ),
        customTags = listOf(CustomTransactionTagEntity("tag-food", "Food")),
        pendingReviews = listOf(
            SmsReviewEntity(3L, "CBE", "review", 102L, null, null, null, "review", "fingerprint")
        ),
        cryptoBalances = listOf(CryptoBalanceEntity("BINANCE", "BTC", "Binance", "0.5", 103L)),
        cryptoTransactions = listOf(
            CryptoTransactionEntity(
                "BINANCE", "crypto-id", "DEPOSIT", "BTC", "0.25", true, 104L,
                "COMPLETED", null, null, null, null, null, null, null
            )
        ),
        propFirmAccounts = listOf(
            PropFirmAccountEntity(4L, "FTMO", "account-key", null, null, "PHASE_1", "ACTIVE", null, null, null, null, 1)
        ),
        propFirmEvents = listOf(
            PropFirmEventEntity(
                id = 5L,
                firmCode = "FTMO",
                accountRef = null,
                kind = "PHASE_PASSED",
                occurredAt = 105L,
                subject = "Passed",
                sender = "FTMO",
                phase = null,
                amountUsd = null,
                ruleName = null,
                sourceEmailKey = "source-event",
                senderEmail = "sender@example.test",
                emailClassification = "LIFECYCLE",
                confidence = 0.99f,
                reasonTags = "TEST",
                requiresReview = false
            )
        ),
        propFirmPayments = listOf(
            PropFirmPaymentEntity(
                id = 6L,
                firmCode = "FTMO",
                accountRef = null,
                kind = "PAYOUT",
                amountUsd = null,
                occurredAt = 106L,
                description = "Payout",
                sourceSubject = "Payout",
                sourceEmailKey = "source-payment"
            )
        ),
        propFirmCertificates = listOf(
            PropFirmCertificateEntity(7L, "FTMO", "content://certificate", "cert.pdf", "application/pdf", 107L)
        )
    )
}
