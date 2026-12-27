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
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFileCodecTest {
    private val password = "correct horse battery staple".toCharArray()

    @Test
    fun `encrypted backup round trips every included table and preference`() {
        val original = samplePayload()
        val encrypted = BackupFileCodec.encodeToByteArray(original, password.copyOf())

        assertFalse(containsBytes(encrypted, "salary-አማ".toByteArray(StandardCharsets.UTF_8)))
        assertFalse(String(encrypted, StandardCharsets.ISO_8859_1).contains("test-account-body"))

        val decoded = BackupFileCodec.readEncrypted(ByteArrayInputStream(encrypted), password.copyOf())
        assertEquals(BackupFileCodec.FORMAT_VERSION, decoded.formatVersion)
        assertEquals(BackupFileCodec.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(original, decoded.payload)
    }

    @Test
    fun `file header and ciphertext interoperate with standard PBKDF2 and GCM`() {
        val encrypted = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())
        val headerLength = 8 + 2 + 2 + 1 + 4 + BackupFileCodec.SALT_BYTES + BackupFileCodec.NONCE_BYTES
        val iterations = ByteBuffer.wrap(encrypted, 13, 4).int
        assertEquals(BackupFileCodec.PBKDF2_ITERATIONS, iterations)
        val salt = encrypted.copyOfRange(17, 17 + BackupFileCodec.SALT_BYTES)
        val nonceStart = 17 + BackupFileCodec.SALT_BYTES
        val nonce = encrypted.copyOfRange(nonceStart, nonceStart + BackupFileCodec.NONCE_BYTES)
        val spec = PBEKeySpec(password, salt, iterations, BackupFileCodec.KEY_BYTES * 8)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        spec.clearPassword()

        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(128, nonce)
            )
            cipher.updateAAD(encrypted.copyOfRange(0, headerLength))
            val plaintext = cipher.doFinal(
                encrypted,
                headerLength,
                encrypted.size - headerLength
            )
            assertEquals(1, ByteBuffer.wrap(plaintext, 0, Int.SIZE_BYTES).int)
            plaintext.fill(0)
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
        }
    }

    @Test
    fun `each backup gets a fresh salt and GCM nonce`() {
        val first = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())
        val second = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())
        val saltStart = 17
        val nonceStart = saltStart + BackupFileCodec.SALT_BYTES
        val nonceEnd = nonceStart + BackupFileCodec.NONCE_BYTES

        assertFalse(
            first.copyOfRange(saltStart, nonceStart)
                .contentEquals(second.copyOfRange(saltStart, nonceStart))
        )
        assertFalse(
            first.copyOfRange(nonceStart, nonceEnd)
                .contentEquals(second.copyOfRange(nonceStart, nonceEnd))
        )
    }

    @Test
    fun `wrong password is rejected by authenticated decryption`() {
        val encrypted = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())

        assertThrows(BackupAuthenticationException::class.java) {
            BackupFileCodec.readEncrypted(
                ByteArrayInputStream(encrypted),
                "not the password".toCharArray()
            )
        }
    }

    @Test
    fun `truncated and damaged files are rejected`() {
        val encrypted = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())
        val truncated = encrypted.copyOf(encrypted.size - 7)
        val damaged = encrypted.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }

        assertThrows(Exception::class.java) {
            BackupFileCodec.readEncrypted(ByteArrayInputStream(truncated), password.copyOf())
        }
        assertThrows(Exception::class.java) {
            BackupFileCodec.readEncrypted(ByteArrayInputStream(damaged), password.copyOf())
        }
    }

    @Test
    fun `newer format and schema versions are rejected before restore`() {
        val encrypted = BackupFileCodec.encodeToByteArray(samplePayload(), password.copyOf())
        val newerFormat = encrypted.copyOf().also { bytes ->
            bytes[9] = (BackupFileCodec.FORMAT_VERSION + 1).toByte()
        }
        val newerSchema = encrypted.copyOf().also { bytes ->
            bytes[10] = 0
            bytes[11] = (BackupFileCodec.CURRENT_SCHEMA_VERSION + 1).toByte()
        }

        assertThrows(UnsupportedBackupVersionException::class.java) {
            BackupFileCodec.readEncrypted(ByteArrayInputStream(newerFormat), password.copyOf())
        }
        assertThrows(UnsupportedBackupVersionException::class.java) {
            BackupFileCodec.readEncrypted(ByteArrayInputStream(newerSchema), password.copyOf())
        }
    }

    @Test
    fun `older supported schema round trips all schema 18 records`() {
        val original = samplePayload()
        val encrypted = BackupFileCodec.encodeToByteArray(
            original,
            password.copyOf(),
            schemaVersion = BackupFileCodec.OLDEST_SUPPORTED_SCHEMA_VERSION
        )

        val decoded = BackupFileCodec.readEncrypted(ByteArrayInputStream(encrypted), password.copyOf())
        assertEquals(BackupFileCodec.OLDEST_SUPPORTED_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(original, decoded.payload)
        assertEquals(original.propFirmCertificates, decoded.payload.propFirmCertificates)
        assertTrue(decoded.payload.propFirmCertificates.isNotEmpty())
    }

    @Test
    fun `large transaction history survives a full encrypted round trip`() {
        val transactionCount = 20_000
        val original = BackupPayload(
            transactions = (1..transactionCount).map { id ->
                TransactionEntity(
                    id = id.toLong(),
                    bankCode = "CBE",
                    accountMask = "****$id",
                    type = if (id % 2 == 0) "CREDIT" else "DEBIT",
                    amount = id.toDouble() / 100.0,
                    description = "History row $id",
                    timestamp = 1_700_000_000_000L + id,
                    smsBody = "Historical SMS record $id",
                    runningBalance = if (id % 3 == 0) null else id.toDouble(),
                    categoryId = if (id % 2 == 0) "tag:food" else null,
                    note = if (id % 5 == 0) "note $id" else null
                )
            }
        )
        val encrypted = BackupFileCodec.encodeToByteArray(original, password.copyOf())
        val decoded = BackupFileCodec.readEncrypted(ByteArrayInputStream(encrypted), password.copyOf())

        assertEquals(transactionCount, decoded.payload.transactions.size)
        assertEquals(original.transactions.first(), decoded.payload.transactions.first())
        assertEquals(original.transactions.last(), decoded.payload.transactions.last())
    }

    private fun containsBytes(source: ByteArray, target: ByteArray): Boolean {
        if (target.isEmpty() || target.size > source.size) return false
        return (0..(source.size - target.size)).any { start ->
            target.indices.all { offset -> source[start + offset] == target[offset] }
        }
    }

    private fun samplePayload(): BackupPayload = BackupPayload(
        bankAccounts = listOf(
            BankAccountEntity(
                id = 3L,
                bankCode = "CBE",
                accountMask = "****1234",
                balance = -10.25,
                lastUpdated = 1_700_000_000_000L
            )
        ),
        transactions = listOf(
            TransactionEntity(
                id = 5L,
                bankCode = "CBE",
                accountMask = "****1234",
                type = "CREDIT",
                amount = 45.5,
                description = "salary-አማ",
                timestamp = 1_700_000_000_001L,
                smsBody = "test-account-body",
                runningBalance = null,
                counterpartyName = "ሰላም",
                counterpartyMask = null,
                accountHolderName = "Account holder",
                linkedTransferGroupId = "transfer-1",
                isInternalTransfer = true,
                categoryId = "tag:salary",
                note = null
            )
        ),
        customTags = listOf(CustomTransactionTagEntity("tag:salary", "Salary")),
        pendingReviews = listOf(
            SmsReviewEntity(
                id = 9L,
                sender = "CBE",
                body = "review body",
                timestamp = 1_700_000_000_002L,
                suggestedBankCode = null,
                suggestedType = "DEBIT",
                suggestedAmount = null,
                reason = "Needs a manual check",
                fingerprint = "fingerprint-1"
            )
        ),
        cryptoBalances = listOf(
            CryptoBalanceEntity("BINANCE", "BTC", "Binance", "0.125", 1_700_000_000_003L)
        ),
        cryptoTransactions = listOf(
            CryptoTransactionEntity(
                exchangeCode = "BINANCE",
                transactionId = "crypto-1",
                kind = "DEPOSIT",
                asset = "BTC",
                amount = "0.025",
                isIncoming = true,
                timestampEpochMs = 1_700_000_000_004L,
                status = "COMPLETED",
                secondaryAmount = null,
                secondaryAsset = null,
                secondaryIsIncoming = null,
                feeAmount = null,
                feeAsset = null,
                details = null,
                counterparty = null
            )
        ),
        propFirmAccounts = listOf(
            PropFirmAccountEntity(
                id = 11L,
                firmCode = "FTMO",
                accountKey = "account-1",
                accountRef = null,
                program = "Challenge",
                phase = "PHASE_1",
                status = "ACTIVE",
                breachRule = null,
                sizeUsd = 10_000.0,
                openedAt = null,
                lastEventAt = 1_700_000_000_005L,
                emailCount = 2
            )
        ),
        propFirmEvents = listOf(
            PropFirmEventEntity(
                id = 12L,
                firmCode = "FTMO",
                accountRef = "account-1",
                kind = "PHASE_PASSED",
                occurredAt = 1_700_000_000_006L,
                subject = "Passed phase",
                sender = "FTMO",
                phase = "PHASE_1",
                amountUsd = null,
                ruleName = null,
                sourceEmailKey = "email-event-1",
                senderEmail = "support@example.test",
                emailClassification = "LIFECYCLE",
                confidence = 0.97f,
                reasonTags = "TEST_FIXTURE",
                requiresReview = false
            )
        ),
        propFirmPayments = listOf(
            PropFirmPaymentEntity(
                id = 13L,
                firmCode = "FTMO",
                accountRef = "account-1",
                kind = "PURCHASE",
                amountUsd = 99.0,
                occurredAt = 1_700_000_000_007L,
                description = "Challenge purchase",
                sourceSubject = "Order receipt",
                sourceEmailKey = "email-payment-1",
                amountUnconfirmed = false,
                amountSource = "MANUAL",
                emailClassification = "PURCHASE_OR_FEE",
                confidence = 0.99f,
                reasonTags = "TEST_FIXTURE"
            )
        ),
        propFirmCertificates = listOf(
            PropFirmCertificateEntity(
                id = 14L,
                firmCode = "FTMO",
                uri = "content://provider/document/1",
                displayName = "certificate.pdf",
                mimeType = "application/pdf",
                importedAt = 1_700_000_000_008L
            )
        ),
        preferences = BackupPreferencesSnapshot(
            overallBudgetEtb = "2500.00",
            providerBudgetsEtb = mapOf("CBE" to "1200.25"),
            propFirmImportConsentGranted = true,
            propFirmLastImportAt = 1_700_000_000_009L
        )
    )
}
