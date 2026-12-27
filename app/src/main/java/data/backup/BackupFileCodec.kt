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
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class InvalidBackupFileException(cause: Throwable? = null) : Exception(cause)
class BackupAuthenticationException(cause: Throwable? = null) : Exception(cause)
class UnsupportedBackupVersionException(
    val isFormatVersion: Boolean,
    val version: Int
) : Exception()

/**
 * Versioned binary envelope for the encrypted backup. All payload bytes are authenticated and
 * encrypted; only the small format/schema/KDF header is visible to a document provider.
 */
object BackupFileCodec {
    const val FORMAT_VERSION = 1
    const val CURRENT_SCHEMA_VERSION = 19
    const val OLDEST_SUPPORTED_SCHEMA_VERSION = 18
    const val PBKDF2_ITERATIONS = 600_000
    const val SALT_BYTES = 16
    const val NONCE_BYTES = 12
    const val KEY_BYTES = 32

    private const val KDF_PBKDF2_HMAC_SHA256 = 1
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val MAX_BACKUP_BYTES = 128 * 1024 * 1024
    private const val MAX_ROWS_PER_TABLE = 250_000
    private const val MAX_STRING_BYTES = 16 * 1024 * 1024
    private const val MAX_PASSWORD_CHARS = 1_024
    private const val HEADER_SIZE = 8 + 2 + 2 + 1 + 4 + SALT_BYTES + NONCE_BYTES
    private val MAGIC = byteArrayOf(0x47, 0x42, 0x52, 0x42, 0x41, 0x43, 0x4b, 0x00) // GBRBACK\0

    fun writeEncrypted(
        output: OutputStream,
        payload: BackupPayload,
        password: CharArray,
        schemaVersion: Int = CURRENT_SCHEMA_VERSION,
        secureRandom: SecureRandom = SecureRandom()
    ) {
        require(password.isNotEmpty() && password.size <= MAX_PASSWORD_CHARS)
        if (schemaVersion !in OLDEST_SUPPORTED_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException(isFormatVersion = false, version = schemaVersion)
        }
        validatePayload(payload)

        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)
        val header = createHeader(schemaVersion, salt, nonce)
        var keyBytes: ByteArray? = null
        try {
            keyBytes = derivePbkdf2HmacSha256(password, salt, PBKDF2_ITERATIONS)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, nonce)
            )
            cipher.updateAAD(header)
            output.write(header)
            val encryptedStream = CipherOutputStream(NonClosingOutputStream(output), cipher)
            val boundedStream = LimitedOutputStream(
                encryptedStream,
                MAX_BACKUP_BYTES - HEADER_SIZE - GCM_TAG_BYTES
            )
            DataOutputStream(boundedStream).use { data ->
                writePayload(data, payload, schemaVersion)
            }
            output.flush()
        } catch (error: GeneralSecurityException) {
            throw InvalidBackupFileException(error)
        } finally {
            header.fill(0)
            salt.fill(0)
            nonce.fill(0)
            keyBytes?.fill(0)
        }
    }

    fun encodeToByteArray(
        payload: BackupPayload,
        password: CharArray,
        schemaVersion: Int = CURRENT_SCHEMA_VERSION,
        secureRandom: SecureRandom = SecureRandom()
    ): ByteArray {
        val output = ByteArrayOutputStream()
        writeEncrypted(output, payload, password, schemaVersion, secureRandom)
        return output.toByteArray()
    }

    fun readEncrypted(input: InputStream, password: CharArray): DecodedBackup {
        if (password.isEmpty() || password.size > MAX_PASSWORD_CHARS) {
            throw BackupAuthenticationException()
        }
        val fileBytes = try {
            readBounded(input)
        } catch (error: IOException) {
            throw InvalidBackupFileException(error)
        }
        if (fileBytes.length < HEADER_SIZE + GCM_TAG_BYTES) throw InvalidBackupFileException()

        val header = fileBytes.bytes.copyOfRange(0, HEADER_SIZE)
        val headerFields = parseHeader(header)
        if (headerFields.formatVersion != FORMAT_VERSION) {
            throw UnsupportedBackupVersionException(true, headerFields.formatVersion)
        }
        if (headerFields.schemaVersion !in OLDEST_SUPPORTED_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException(false, headerFields.schemaVersion)
        }
        if (headerFields.kdfId != KDF_PBKDF2_HMAC_SHA256 ||
            headerFields.iterations != PBKDF2_ITERATIONS
        ) {
            throw InvalidBackupFileException()
        }

        val encryptedLength = fileBytes.length - HEADER_SIZE
        var keyBytes: ByteArray? = null
        val plaintext = try {
            keyBytes = derivePbkdf2HmacSha256(
                password,
                headerFields.salt,
                headerFields.iterations
            )
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, headerFields.nonce)
            )
            cipher.updateAAD(header)
            cipher.doFinal(fileBytes.bytes, HEADER_SIZE, encryptedLength)
        } catch (error: AEADBadTagException) {
            throw BackupAuthenticationException(error)
        } catch (error: GeneralSecurityException) {
            throw InvalidBackupFileException(error)
        } finally {
            keyBytes?.fill(0)
            headerFields.salt.fill(0)
            headerFields.nonce.fill(0)
            fileBytes.bytes.fill(0)
        }

        try {
            val payload = decodePayload(plaintext, headerFields.schemaVersion)
            validatePayload(payload)
            return DecodedBackup(
                formatVersion = headerFields.formatVersion,
                schemaVersion = headerFields.schemaVersion,
                payload = payload
            )
        } catch (error: Exception) {
            throw InvalidBackupFileException(error)
        } finally {
            plaintext.fill(0)
            header.fill(0)
        }
    }

    private data class HeaderFields(
        val formatVersion: Int,
        val schemaVersion: Int,
        val kdfId: Int,
        val iterations: Int,
        val salt: ByteArray,
        val nonce: ByteArray
    )

    private fun createHeader(schemaVersion: Int, salt: ByteArray, nonce: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream(HEADER_SIZE)
        DataOutputStream(bytes).use { output ->
            output.write(MAGIC)
            output.writeShort(FORMAT_VERSION)
            output.writeShort(schemaVersion)
            output.writeByte(KDF_PBKDF2_HMAC_SHA256)
            output.writeInt(PBKDF2_ITERATIONS)
            output.write(salt)
            output.write(nonce)
        }
        return bytes.toByteArray()
    }

    private fun parseHeader(header: ByteArray): HeaderFields {
        try {
            DataInputStream(ByteArrayInputStream(header)).use { input ->
                val magic = ByteArray(MAGIC.size)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC)) throw InvalidBackupFileException()
                val formatVersion = input.readUnsignedShort()
                val schemaVersion = input.readUnsignedShort()
                val kdfId = input.readUnsignedByte()
                val iterations = input.readInt()
                val salt = ByteArray(SALT_BYTES).also(input::readFully)
                val nonce = ByteArray(NONCE_BYTES).also(input::readFully)
                if (input.read() != -1) throw InvalidBackupFileException()
                return HeaderFields(formatVersion, schemaVersion, kdfId, iterations, salt, nonce)
            }
        } catch (error: IOException) {
            throw InvalidBackupFileException(error)
        }
    }

    private class NonClosingOutputStream(output: OutputStream) : FilterOutputStream(output) {
        override fun close() = flush()
    }

    private class LimitedOutputStream(output: OutputStream, private val limit: Int) :
        FilterOutputStream(output) {
        private var written = 0

        override fun write(value: Int) {
            ensureCapacity(1)
            out.write(value)
            written++
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (offset < 0 || length < 0 || offset > buffer.size - length) {
                throw IndexOutOfBoundsException()
            }
            ensureCapacity(length)
            out.write(buffer, offset, length)
            written += length
        }

        private fun ensureCapacity(length: Int) {
            if (length > limit - written) throw InvalidBackupFileException()
        }
    }

    private data class BoundedBytes(val bytes: ByteArray, val length: Int)

    private class ExposedByteArrayOutputStream : ByteArrayOutputStream(16 * 1024) {
        fun boundedBytes() = BoundedBytes(buf, count)
        fun wipe() {
            buf.fill(0)
            reset()
        }
    }

    private fun readBounded(input: InputStream): BoundedBytes {
        val output = ExposedByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) {
                    val singleByte = input.read()
                    if (singleByte < 0) break
                    if (output.size() >= MAX_BACKUP_BYTES) throw InvalidBackupFileException()
                    output.write(singleByte)
                    continue
                }
                if (output.size() + count > MAX_BACKUP_BYTES) throw InvalidBackupFileException()
                output.write(buffer, 0, count)
            }
            return output.boundedBytes()
        } catch (error: Exception) {
            output.wipe()
            throw error
        } finally {
            buffer.fill(0)
        }
    }

    private fun writePayload(
        output: DataOutputStream,
        payload: BackupPayload,
        schemaVersion: Int
    ) {
        output.writeRows(payload.bankAccounts) { row ->
            writeLong(row.id)
            writeString(row.bankCode)
            writeString(row.accountMask)
            writeDouble(row.balance)
            writeLong(row.lastUpdated)
        }
        output.writeRows(payload.transactions) { row ->
            writeLong(row.id)
            writeString(row.bankCode)
            writeString(row.accountMask)
            writeString(row.type)
            writeDouble(row.amount)
            writeString(row.description)
            writeLong(row.timestamp)
            writeString(row.smsBody)
            writeNullableDouble(row.runningBalance)
            writeNullableString(row.counterpartyName)
            writeNullableString(row.counterpartyMask)
            writeNullableString(row.accountHolderName)
            writeNullableString(row.linkedTransferGroupId)
            writeNullableBoolean(row.isInternalTransfer)
            writeNullableString(row.categoryId)
            writeNullableString(row.note)
        }
        output.writeRows(payload.customTags) { row ->
            writeString(row.id)
            writeString(row.name)
        }
        output.writeRows(payload.pendingReviews) { row ->
            writeLong(row.id)
            writeString(row.sender)
            writeString(row.body)
            writeLong(row.timestamp)
            writeNullableString(row.suggestedBankCode)
            writeNullableString(row.suggestedType)
            writeNullableDouble(row.suggestedAmount)
            writeString(row.reason)
            writeString(row.fingerprint)
        }
        output.writeRows(payload.cryptoBalances) { row ->
            writeString(row.exchangeCode)
            writeString(row.asset)
            writeString(row.exchangeName)
            writeString(row.amount)
            writeLong(row.asOfEpochMs)
        }
        output.writeRows(payload.cryptoTransactions) { row ->
            writeString(row.exchangeCode)
            writeString(row.transactionId)
            writeString(row.kind)
            writeString(row.asset)
            writeString(row.amount)
            writeBoolean(row.isIncoming)
            writeLong(row.timestampEpochMs)
            writeString(row.status)
            writeNullableString(row.secondaryAmount)
            writeNullableString(row.secondaryAsset)
            writeNullableBoolean(row.secondaryIsIncoming)
            writeNullableString(row.feeAmount)
            writeNullableString(row.feeAsset)
            writeNullableString(row.details)
            writeNullableString(row.counterparty)
        }
        output.writeRows(payload.propFirmAccounts) { row ->
            writeLong(row.id)
            writeString(row.firmCode)
            writeString(row.accountKey)
            writeNullableString(row.accountRef)
            writeNullableString(row.program)
            writeString(row.phase)
            writeString(row.status)
            writeNullableString(row.breachRule)
            writeNullableDouble(row.sizeUsd)
            writeNullableLong(row.openedAt)
            writeNullableLong(row.lastEventAt)
            writeInt(row.emailCount)
        }
        output.writeRows(payload.propFirmEvents) { row ->
            writeLong(row.id)
            writeString(row.firmCode)
            writeNullableString(row.accountRef)
            writeString(row.kind)
            writeLong(row.occurredAt)
            writeString(row.subject)
            writeString(row.sender)
            writeNullableString(row.phase)
            writeNullableDouble(row.amountUsd)
            writeNullableString(row.ruleName)
            writeString(row.sourceEmailKey)
            writeString(row.senderEmail)
            writeString(row.emailClassification)
            writeFloat(row.confidence)
            writeString(row.reasonTags)
            writeBoolean(row.requiresReview)
        }
        output.writeRows(payload.propFirmPayments) { row ->
            writeLong(row.id)
            writeString(row.firmCode)
            writeNullableString(row.accountRef)
            writeString(row.kind)
            writeNullableDouble(row.amountUsd)
            writeLong(row.occurredAt)
            writeString(row.description)
            writeString(row.sourceSubject)
            writeString(row.sourceEmailKey)
            writeBoolean(row.amountUnconfirmed)
            writeNullableString(row.amountSource)
            writeString(row.emailClassification)
            writeFloat(row.confidence)
            writeString(row.reasonTags)
        }
        if (schemaVersion >= 18) {
            output.writeRows(payload.propFirmCertificates) { row ->
                writeLong(row.id)
                writeString(row.firmCode)
                writeString(row.uri)
                writeString(row.displayName)
                writeString(row.mimeType)
                writeLong(row.importedAt)
            }
        }
        output.writeNullableString(payload.preferences.overallBudgetEtb)
        output.writeRows(payload.preferences.providerBudgetsEtb.toSortedMap().toList()) { (code, amount) ->
            writeString(code)
            writeString(amount)
        }
        output.writeBoolean(payload.preferences.propFirmImportConsentGranted)
        output.writeLong(payload.preferences.propFirmLastImportAt)
    }

    private fun decodePayload(bytes: ByteArray, schemaVersion: Int): BackupPayload {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val bankAccounts = input.readRows {
                BankAccountEntity(
                    id = readLong(),
                    bankCode = readString(),
                    accountMask = readString(),
                    balance = readDouble(),
                    lastUpdated = readLong()
                )
            }
            val transactions = input.readRows {
                TransactionEntity(
                    id = readLong(),
                    bankCode = readString(),
                    accountMask = readString(),
                    type = readString(),
                    amount = readDouble(),
                    description = readString(),
                    timestamp = readLong(),
                    smsBody = readString(),
                    runningBalance = readNullableDouble(),
                    counterpartyName = readNullableString(),
                    counterpartyMask = readNullableString(),
                    accountHolderName = readNullableString(),
                    linkedTransferGroupId = readNullableString(),
                    isInternalTransfer = readNullableBoolean(),
                    categoryId = readNullableString(),
                    note = readNullableString()
                )
            }
            val customTags = input.readRows {
                CustomTransactionTagEntity(
                    id = readString(),
                    name = readString()
                )
            }
            val pendingReviews = input.readRows {
                SmsReviewEntity(
                    id = readLong(),
                    sender = readString(),
                    body = readString(),
                    timestamp = readLong(),
                    suggestedBankCode = readNullableString(),
                    suggestedType = readNullableString(),
                    suggestedAmount = readNullableDouble(),
                    reason = readString(),
                    fingerprint = readString()
                )
            }
            val cryptoBalances = input.readRows {
                CryptoBalanceEntity(
                    exchangeCode = readString(),
                    asset = readString(),
                    exchangeName = readString(),
                    amount = readString(),
                    asOfEpochMs = readLong()
                )
            }
            val cryptoTransactions = input.readRows {
                CryptoTransactionEntity(
                    exchangeCode = readString(),
                    transactionId = readString(),
                    kind = readString(),
                    asset = readString(),
                    amount = readString(),
                    isIncoming = readBooleanStrict(),
                    timestampEpochMs = readLong(),
                    status = readString(),
                    secondaryAmount = readNullableString(),
                    secondaryAsset = readNullableString(),
                    secondaryIsIncoming = readNullableBoolean(),
                    feeAmount = readNullableString(),
                    feeAsset = readNullableString(),
                    details = readNullableString(),
                    counterparty = readNullableString()
                )
            }
            val propFirmAccounts = input.readRows {
                PropFirmAccountEntity(
                    id = readLong(),
                    firmCode = readString(),
                    accountKey = readString(),
                    accountRef = readNullableString(),
                    program = readNullableString(),
                    phase = readString(),
                    status = readString(),
                    breachRule = readNullableString(),
                    sizeUsd = readNullableDouble(),
                    openedAt = readNullableLong(),
                    lastEventAt = readNullableLong(),
                    emailCount = readInt()
                )
            }
            val propFirmEvents = input.readRows {
                PropFirmEventEntity(
                    id = readLong(),
                    firmCode = readString(),
                    accountRef = readNullableString(),
                    kind = readString(),
                    occurredAt = readLong(),
                    subject = readString(),
                    sender = readString(),
                    phase = readNullableString(),
                    amountUsd = readNullableDouble(),
                    ruleName = readNullableString(),
                    sourceEmailKey = readString(),
                    senderEmail = readString(),
                    emailClassification = readString(),
                    confidence = readFloat(),
                    reasonTags = readString(),
                    requiresReview = readBooleanStrict()
                )
            }
            val propFirmPayments = input.readRows {
                PropFirmPaymentEntity(
                    id = readLong(),
                    firmCode = readString(),
                    accountRef = readNullableString(),
                    kind = readString(),
                    amountUsd = readNullableDouble(),
                    occurredAt = readLong(),
                    description = readString(),
                    sourceSubject = readString(),
                    sourceEmailKey = readString(),
                    amountUnconfirmed = readBooleanStrict(),
                    amountSource = readNullableString(),
                    emailClassification = readString(),
                    confidence = readFloat(),
                    reasonTags = readString()
                )
            }
            val propFirmCertificates = if (schemaVersion >= 18) {
                input.readRows {
                    PropFirmCertificateEntity(
                        id = readLong(),
                        firmCode = readString(),
                        uri = readString(),
                        displayName = readString(),
                        mimeType = readString(),
                        importedAt = readLong()
                    )
                }
            } else {
                emptyList()
            }
            val overallBudgetEtb = input.readNullableString()
            val providerBudgetsEtb = input.readRows {
                readString() to readString()
            }.toMapChecked()
            val preferences = BackupPreferencesSnapshot(
                overallBudgetEtb = overallBudgetEtb,
                providerBudgetsEtb = providerBudgetsEtb,
                propFirmImportConsentGranted = input.readBooleanStrict(),
                propFirmLastImportAt = input.readLong()
            )
            if (input.read() != -1) throw InvalidBackupFileException()
            return BackupPayload(
                bankAccounts = bankAccounts,
                transactions = transactions,
                customTags = customTags,
                pendingReviews = pendingReviews,
                cryptoBalances = cryptoBalances,
                cryptoTransactions = cryptoTransactions,
                propFirmAccounts = propFirmAccounts,
                propFirmEvents = propFirmEvents,
                propFirmPayments = propFirmPayments,
                propFirmCertificates = propFirmCertificates,
                preferences = preferences
            )
        }
    }

    private fun <T> DataOutputStream.writeRows(rows: List<T>, writeRow: DataOutputStream.(T) -> Unit) {
        if (rows.size > MAX_ROWS_PER_TABLE) throw InvalidBackupFileException()
        writeInt(rows.size)
        rows.forEach { row -> writeRow(row) }
    }

    private fun <T> DataInputStream.readRows(readRow: DataInputStream.() -> T): List<T> {
        val count = readInt()
        if (count !in 0..MAX_ROWS_PER_TABLE) throw InvalidBackupFileException()
        val rows = ArrayList<T>(count)
        repeat(count) { rows += readRow() }
        return rows
    }

    private fun <K, V> List<Pair<K, V>>.toMapChecked(): Map<K, V> {
        if (size != distinctBy { it.first }.size) throw InvalidBackupFileException()
        return toMap()
    }

    private fun DataOutputStream.writeString(value: String) {
        val encoded = try {
            val buffer = StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(value))
            try {
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                bytes
            } finally {
                if (buffer.hasArray()) buffer.array().fill(0)
            }
        } catch (error: CharacterCodingException) {
            throw InvalidBackupFileException(error)
        }
        try {
            if (encoded.size > MAX_STRING_BYTES) throw InvalidBackupFileException()
            writeInt(encoded.size)
            write(encoded)
        } finally {
            encoded.fill(0)
        }
    }

    private fun DataInputStream.readString(): String {
        val length = readInt()
        if (length !in 0..MAX_STRING_BYTES) throw InvalidBackupFileException()
        val encoded = ByteArray(length)
        return try {
            readFully(encoded)
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(encoded))
                .toString()
        } catch (error: CharacterCodingException) {
            throw InvalidBackupFileException(error)
        } finally {
            encoded.fill(0)
        }
    }

    private fun DataOutputStream.writeNullableString(value: String?) {
        writeByte(if (value == null) 0 else 1)
        if (value != null) writeString(value)
    }

    private fun DataInputStream.readNullableString(): String? = when (val flag = readUnsignedByte()) {
        0 -> null
        1 -> readString()
        else -> throw InvalidBackupFileException()
    }

    private fun DataOutputStream.writeBoolean(value: Boolean) = writeByte(if (value) 1 else 0)

    private fun DataInputStream.readBooleanStrict(): Boolean = when (readUnsignedByte()) {
        0 -> false
        1 -> true
        else -> throw InvalidBackupFileException()
    }

    private fun DataOutputStream.writeNullableBoolean(value: Boolean?) {
        writeByte(
            when (value) {
                null -> 0
                false -> 1
                true -> 2
            }
        )
    }

    private fun DataInputStream.readNullableBoolean(): Boolean? = when (readUnsignedByte()) {
        0 -> null
        1 -> false
        2 -> true
        else -> throw InvalidBackupFileException()
    }

    private fun DataOutputStream.writeNullableLong(value: Long?) {
        writeBoolean(value != null)
        if (value != null) writeLong(value)
    }

    private fun DataInputStream.readNullableLong(): Long? =
        if (readBooleanStrict()) readLong() else null

    private fun DataOutputStream.writeNullableDouble(value: Double?) {
        writeBoolean(value != null)
        if (value != null) writeDouble(value)
    }

    private fun DataInputStream.readNullableDouble(): Double? =
        if (readBooleanStrict()) readDouble() else null

    private fun DataOutputStream.writeDouble(value: Double) = writeLong(java.lang.Double.doubleToRawLongBits(value))
    private fun DataInputStream.readDouble(): Double = java.lang.Double.longBitsToDouble(readLong())
    private fun DataOutputStream.writeFloat(value: Float) = writeInt(java.lang.Float.floatToRawIntBits(value))
    private fun DataInputStream.readFloat(): Float = java.lang.Float.intBitsToFloat(readInt())

    private fun validatePayload(payload: BackupPayload) {
        if (payload.propFirmEvents.any { !it.confidence.isFinite() } ||
            payload.propFirmPayments.any { !it.confidence.isFinite() }
        ) {
            throw InvalidBackupFileException()
        }
        if (payload.bankAccounts.any { it.id <= 0L || !it.balance.isFinite() } ||
            payload.transactions.any {
                it.id <= 0L || !it.amount.isFinite() ||
                    (it.runningBalance != null && !it.runningBalance.isFinite())
            } ||
            payload.pendingReviews.any {
                it.id <= 0L || (it.suggestedAmount != null && !it.suggestedAmount.isFinite())
            } ||
            payload.propFirmAccounts.any {
                it.id <= 0L || (it.sizeUsd != null && !it.sizeUsd.isFinite()) || it.emailCount < 0
            } ||
            payload.propFirmEvents.any {
                it.id <= 0L || (it.amountUsd != null && !it.amountUsd.isFinite())
            } ||
            payload.propFirmPayments.any {
                it.id <= 0L || (it.amountUsd != null && !it.amountUsd.isFinite())
            } ||
            payload.propFirmCertificates.any { it.id <= 0L }
        ) {
            throw InvalidBackupFileException()
        }
        if (payload.customTags.any { it.id.isBlank() } || payload.preferences.propFirmLastImportAt < 0L) {
            throw InvalidBackupFileException()
        }
        if (payload.preferences.overallBudgetEtb?.isValidPositiveBudget() == false ||
            payload.preferences.providerBudgetsEtb.any { (code, amount) ->
                code != code.trim().uppercase(Locale.ROOT) ||
                    !amount.isValidPositiveBudget() ||
                    !com.gebetabirr.ethiopia.data.registry.BankRegistry.allBanks
                        .any { bank -> bank.code == code }
            }
        ) {
            throw InvalidBackupFileException()
        }
        ensureUnique(payload.bankAccounts) { it.id }
        ensureUnique(payload.bankAccounts) { it.bankCode to it.accountMask }
        ensureUnique(payload.transactions) { it.id }
        ensureUnique(payload.customTags) { it.id }
        ensureUnique(payload.pendingReviews) { it.id }
        ensureUnique(payload.pendingReviews) { it.fingerprint }
        ensureUnique(payload.cryptoBalances) { it.exchangeCode to it.asset }
        ensureUnique(payload.cryptoTransactions) { it.exchangeCode to it.transactionId }
        ensureUnique(payload.propFirmAccounts) { it.id }
        ensureUnique(payload.propFirmAccounts) { it.firmCode to it.accountKey }
        ensureUnique(payload.propFirmEvents) { it.id }
        ensureUnique(payload.propFirmEvents) { it.sourceEmailKey }
        ensureUnique(payload.propFirmPayments) { it.id }
        ensureUnique(payload.propFirmPayments) { it.sourceEmailKey }
        ensureUnique(payload.propFirmCertificates) { it.id }
        ensureUnique(payload.propFirmCertificates) { it.firmCode to it.uri }
        if (payload.transactions.size > MAX_ROWS_PER_TABLE ||
            payload.bankAccounts.size > MAX_ROWS_PER_TABLE ||
            payload.customTags.size > MAX_ROWS_PER_TABLE ||
            payload.pendingReviews.size > MAX_ROWS_PER_TABLE ||
            payload.cryptoBalances.size > MAX_ROWS_PER_TABLE ||
            payload.cryptoTransactions.size > MAX_ROWS_PER_TABLE ||
            payload.propFirmAccounts.size > MAX_ROWS_PER_TABLE ||
            payload.propFirmEvents.size > MAX_ROWS_PER_TABLE ||
            payload.propFirmPayments.size > MAX_ROWS_PER_TABLE ||
            payload.propFirmCertificates.size > MAX_ROWS_PER_TABLE
        ) {
            throw InvalidBackupFileException()
        }
    }

    private inline fun <T, K> ensureUnique(rows: List<T>, key: (T) -> K) {
        val seen = HashSet<K>(rows.size)
        rows.forEach { row ->
            if (!seen.add(key(row))) throw InvalidBackupFileException()
        }
    }

    /** PBKDF2 as specified by RFC 8018; Mac/HmacSHA256 is available from Android API 24. */
    private fun derivePbkdf2HmacSha256(
        password: CharArray,
        salt: ByteArray,
        iterations: Int
    ): ByteArray {
        val passwordBytes = try {
            val encoded = StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(password))
            try {
                val bytes = ByteArray(encoded.remaining())
                encoded.get(bytes)
                bytes
            } finally {
                if (encoded.hasArray()) encoded.array().fill(0)
            }
        } catch (error: CharacterCodingException) {
            throw InvalidBackupFileException(error)
        }
        var u = ByteArray(0)
        var accumulator = ByteArray(0)
        val saltBlock = ByteArray(salt.size + 4)
        try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            System.arraycopy(salt, 0, saltBlock, 0, salt.size)
            saltBlock[saltBlock.lastIndex] = 1
            u = mac.doFinal(saltBlock)
            accumulator = u.clone()
            for (iteration in 1 until iterations) {
                val next = mac.doFinal(u)
                u.fill(0)
                u = next
                for (index in accumulator.indices) {
                    accumulator[index] = (accumulator[index].toInt() xor u[index].toInt()).toByte()
                }
            }
            return accumulator.clone().also { result ->
                if (result.size != KEY_BYTES) {
                    result.fill(0)
                    throw InvalidBackupFileException()
                }
            }
        } catch (error: GeneralSecurityException) {
            throw InvalidBackupFileException(error)
        } finally {
            passwordBytes.fill(0)
            saltBlock.fill(0)
            u.fill(0)
            accumulator.fill(0)
        }
    }
}

