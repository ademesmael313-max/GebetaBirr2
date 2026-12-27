package com.gebetabirr.ethiopia.data.local.datastore

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

internal data class PinSecurityRecord(
    val appLockEnabled: Boolean = false,
    val saltHex: String? = null,
    val verifierHex: String? = null,
    val pendingSaltHex: String? = null,
    val pendingVerifierHex: String? = null,
    /** Read only by the one-time migration path; never returned by UserPreferences or UI state. */
    val legacyPin: String? = null,
    val failedAttempts: Int = 0,
    val lockoutLevel: Int = 0,
    val lockoutUntilElapsed: Long = 0L,
    val lockoutDurationMillis: Long = 0L,
    val lastElapsedRealtime: Long = 0L,
    val lockoutBootCount: Long? = null
) {
    val isPinSet: Boolean
        get() = (saltHex != null && verifierHex != null) || !legacyPin.isNullOrEmpty()

    val hasVerifier: Boolean
        get() = saltHex != null && verifierHex != null

    override fun toString(): String =
        "PinSecurityRecord(appLockEnabled=$appLockEnabled, isPinSet=$isPinSet, " +
            "failedAttempts=$failedAttempts, lockoutLevel=$lockoutLevel, " +
            "legacyPin=<redacted>)"
}

internal interface PinSecurityStore {
    suspend fun read(): PinSecurityRecord
    suspend fun update(transform: (PinSecurityRecord) -> PinSecurityRecord): PinSecurityRecord
}

internal interface PinHmacKeyProvider {
    fun existingKey(): SecretKey?
    fun getOrCreateKey(): SecretKey
    fun replaceKey(): SecretKey
}

internal interface PinMonotonicClock {
    fun elapsedRealtimeMillis(): Long
    /** Null means the platform boot counter could not be read; elapsedRealtime remains the fallback. */
    fun bootCount(): Long?
}

internal fun interface PinSaltGenerator {
    fun newSalt(): ByteArray
}

internal sealed interface PinVerificationResult {
    data object Verified : PinVerificationResult
    data object Incorrect : PinVerificationResult
    data class LockedOut(val remainingMillis: Long) : PinVerificationResult
    data object KeyUnavailable : PinVerificationResult
}

internal data class PinLockoutStatus(val remainingMillis: Long) {
    val isLockedOut: Boolean get() = remainingMillis > 0L
}

/**
 * PIN verifier and retry policy. PINs are only accepted as short-lived method arguments; only a
 * salted HMAC made with a non-exportable platform key is persisted after legacy migration.
 */
internal class PinSecurityManager(
    private val store: PinSecurityStore,
    private val keyProvider: PinHmacKeyProvider,
    private val clock: PinMonotonicClock,
    private val saltGenerator: PinSaltGenerator
) {
    private val mutex = Mutex()

    suspend fun pinIsSet(): Boolean = store.read().isPinSet

    suspend fun isAppLockEnabled(): Boolean = store.read().appLockEnabled

    suspend fun migrateLegacyPinIfNeeded() = mutex.withLock {
        migrateLegacyPinUnlocked()
    }

    suspend fun verifyPin(pin: String): PinVerificationResult = mutex.withLock {
        if (!pin.isValidFourDigitPin()) return@withLock PinVerificationResult.Incorrect

        val lockout = lockoutStatusUnlocked()
        if (lockout.isLockedOut) {
            return@withLock PinVerificationResult.LockedOut(lockout.remainingMillis)
        }

        if (!migrateLegacyPinUnlocked()) return@withLock PinVerificationResult.KeyUnavailable
        val record = store.read()
        if (!record.hasVerifier) return@withLock PinVerificationResult.KeyUnavailable

        val key = try {
            keyProvider.existingKey() ?: return@withLock PinVerificationResult.KeyUnavailable
        } catch (_: Exception) {
            return@withLock PinVerificationResult.KeyUnavailable
        }
        val salt = record.saltHex?.decodeHex() ?: return@withLock PinVerificationResult.KeyUnavailable
        val expected = record.verifierHex?.decodeHex() ?: return@withLock PinVerificationResult.KeyUnavailable
        val actual = try {
            hmac(key, salt, pin)
        } catch (_: Exception) {
            return@withLock PinVerificationResult.KeyUnavailable
        }

        if (MessageDigest.isEqual(expected, actual)) {
            resetFailuresUnlocked()
            PinVerificationResult.Verified
        } else {
            recordWrongAttemptUnlocked()
        }
    }

    suspend fun lockoutStatus(): PinLockoutStatus = mutex.withLock {
        lockoutStatusUnlocked()
    }

    /** Save a new PIN atomically; [enableLock] null preserves the current enabled state. */
    suspend fun savePin(pin: String, enableLock: Boolean? = null, replaceLostKey: Boolean = false) =
        mutex.withLock {
            require(pin.isValidFourDigitPin()) { "PIN must contain exactly four digits" }

            var key = if (replaceLostKey) {
                keyProvider.replaceKey()
            } else {
                try {
                    keyProvider.getOrCreateKey()
                } catch (_: Exception) {
                    keyProvider.replaceKey()
                }
            }
            val salt = saltGenerator.newSalt().also {
                require(it.size >= MIN_SALT_BYTES) { "PIN salt is too short" }
            }
            val saltHex = salt.toHex()
            val verifierBytes = try {
                hmac(key, salt, pin)
            } catch (error: Exception) {
                if (replaceLostKey) throw error
                key = keyProvider.replaceKey()
                hmac(key, salt, pin)
            }
            val verifierHex = verifierBytes.toHex()

            store.update { latest ->
                // Keep the active verifier and any legacy value until the staged value is read
                // back and authenticated below. DataStore's edit remains atomic for each stage.
                latest.copy(
                    pendingSaltHex = saltHex,
                    pendingVerifierHex = verifierHex
                )
            }
            val staged = store.read()
            val stagedSalt = staged.pendingSaltHex?.decodeHex()
            val stagedVerifier = staged.pendingVerifierHex?.decodeHex()
            val stagedMatches = stagedSalt != null && stagedVerifier != null &&
                MessageDigest.isEqual(stagedVerifier, hmac(key, stagedSalt, pin))
            if (!stagedMatches) {
                throw IllegalStateException("Could not verify staged PIN verifier")
            }

            store.update { latest ->
                if (latest.pendingSaltHex != saltHex || latest.pendingVerifierHex != verifierHex) {
                    latest
                } else {
                    latest.copy(
                        appLockEnabled = enableLock ?: latest.appLockEnabled,
                        saltHex = saltHex,
                        verifierHex = verifierHex,
                        pendingSaltHex = null,
                        pendingVerifierHex = null,
                        legacyPin = null,
                        failedAttempts = 0,
                        lockoutLevel = 0,
                        lockoutUntilElapsed = 0L,
                        lockoutDurationMillis = 0L,
                        lastElapsedRealtime = clock.elapsedRealtimeMillis(),
                        lockoutBootCount = clock.bootCount()
                    )
                }
            }
            val saved = store.read()
            val savedSalt = saved.saltHex?.decodeHex()
            val savedVerifier = saved.verifierHex?.decodeHex()
            val savedMatches = saved.saltHex == saltHex && saved.verifierHex == verifierHex &&
                savedSalt != null && savedVerifier != null &&
                MessageDigest.isEqual(savedVerifier, hmac(key, savedSalt, pin))
            if (!savedMatches) throw IllegalStateException("Could not verify saved PIN verifier")
        }

    suspend fun setAppLockEnabled(enabled: Boolean) = mutex.withLock {
        store.update { record ->
            if (enabled && !record.isPinSet) {
                record
            } else if (enabled) {
                record.copy(appLockEnabled = true)
            } else {
                record.copy(
                    appLockEnabled = false,
                    failedAttempts = 0,
                    lockoutLevel = 0,
                    lockoutUntilElapsed = 0L,
                    lockoutDurationMillis = 0L,
                    lastElapsedRealtime = clock.elapsedRealtimeMillis(),
                    lockoutBootCount = clock.bootCount()
                )
            }
        }
    }

    /** A successful biometric authentication is also a successful unlock, not a PIN failure. */
    suspend fun recordBiometricUnlock() = mutex.withLock {
        resetFailuresUnlocked()
    }

    private suspend fun migrateLegacyPinUnlocked(): Boolean {
        var record = store.read()
        val legacyPin = record.legacyPin ?: run {
            if (record.pendingSaltHex != null || record.pendingVerifierHex != null) {
                // A staged PIN change without a legacy PIN was interrupted. The active verifier
                // was never replaced, so discard only the uncommitted staging data.
                store.update { current ->
                    if (current.legacyPin == null) {
                        current.copy(pendingSaltHex = null, pendingVerifierHex = null)
                    } else {
                        current
                    }
                }
                record = store.read()
            }
            return record.hasVerifier
        }
        if (!legacyPin.isValidFourDigitPin()) return false

        val existingKey = try {
            keyProvider.existingKey()
        } catch (_: Exception) {
            null
        }

        // Recover a staged migration after process death: verify it with the still-present legacy
        // PIN before promoting it and removing the old value.
        val pendingSalt = record.pendingSaltHex?.decodeHex()
        val pendingVerifier = record.pendingVerifierHex?.decodeHex()
        if (existingKey != null && pendingSalt != null && pendingVerifier != null) {
            val pendingMatches = runCatching {
                MessageDigest.isEqual(pendingVerifier, hmac(existingKey, pendingSalt, legacyPin))
            }.getOrDefault(false)
            if (pendingMatches) {
                return promoteLegacyMigration(legacyPin, record.pendingSaltHex!!, record.pendingVerifierHex!!)
            }
        }

        // If a previous stage was already committed before interruption, verify that value before
        // removing the old PIN. This also keeps a migration retry idempotent.
        var key = existingKey
        val activeSalt = record.saltHex?.decodeHex()
        val activeVerifier = record.verifierHex?.decodeHex()
        if (key != null && activeSalt != null && activeVerifier != null) {
            val activeMatches = runCatching {
                MessageDigest.isEqual(activeVerifier, hmac(key, activeSalt, legacyPin))
            }.getOrDefault(false)
            if (activeMatches) {
                store.update { current ->
                    if (current.legacyPin == legacyPin) {
                        current.copy(
                            legacyPin = null,
                            pendingSaltHex = null,
                            pendingVerifierHex = null
                        )
                    } else {
                        current
                    }
                }
                return store.read().legacyPin == null
            }
        }

        // A legacy PIN is still available, so a missing/lost key can be safely replaced and the
        // verifier re-derived. Without that legacy value this replacement is never automatic.
        key = try {
            if (key == null || record.hasVerifier) keyProvider.replaceKey()
            else keyProvider.getOrCreateKey()
        } catch (_: Exception) {
            return false
        }
        val salt = saltGenerator.newSalt().also {
            if (it.size < MIN_SALT_BYTES) return false
        }
        val saltHex = salt.toHex()
        val verifierHex = try {
            hmac(key, salt, legacyPin).toHex()
        } catch (_: Exception) {
            return false
        }

        store.update { current ->
            if (current.legacyPin == legacyPin) {
                current.copy(pendingSaltHex = saltHex, pendingVerifierHex = verifierHex)
            } else {
                current
            }
        }
        record = store.read()
        if (record.legacyPin != legacyPin || record.pendingSaltHex != saltHex ||
            record.pendingVerifierHex != verifierHex
        ) return false

        val storedSalt = record.pendingSaltHex.decodeHex() ?: return false
        val storedVerifier = record.pendingVerifierHex.decodeHex() ?: return false
        val stageVerified = try {
            MessageDigest.isEqual(storedVerifier, hmac(key, storedSalt, legacyPin))
        } catch (_: Exception) {
            false
        }
        if (!stageVerified) return false

        return promoteLegacyMigration(legacyPin, saltHex, verifierHex)
    }

    private suspend fun promoteLegacyMigration(
        legacyPin: String,
        saltHex: String,
        verifierHex: String
    ): Boolean {
        store.update { current ->
            if (current.legacyPin == legacyPin &&
                current.pendingSaltHex == saltHex &&
                current.pendingVerifierHex == verifierHex
            ) {
                current.copy(
                    saltHex = saltHex,
                    verifierHex = verifierHex,
                    pendingSaltHex = null,
                    pendingVerifierHex = null,
                    legacyPin = null
                )
            } else {
                current
            }
        }
        val promoted = store.read()
        return promoted.legacyPin == null && promoted.saltHex == saltHex &&
            promoted.verifierHex == verifierHex
    }

    private suspend fun lockoutStatusUnlocked(): PinLockoutStatus {
        var record = store.read()
        if (record.lockoutUntilElapsed <= 0L) return PinLockoutStatus(0L)

        val now = clock.elapsedRealtimeMillis().coerceAtLeast(0L)
        val currentBootCount = clock.bootCount()
        val rebootDetected = (currentBootCount != null && record.lockoutBootCount != null &&
            currentBootCount != record.lockoutBootCount) || now < record.lastElapsedRealtime

        if (rebootDetected) {
            val duration = record.lockoutDurationMillis.coerceAtLeast(BASE_LOCKOUT_MILLIS)
            record = store.update { current ->
                if (current.lockoutUntilElapsed <= 0L) {
                    current
                } else {
                    current.copy(
                        lockoutUntilElapsed = now + duration,
                        lockoutDurationMillis = duration,
                        lastElapsedRealtime = now,
                        lockoutBootCount = currentBootCount ?: current.lockoutBootCount
                    )
                }
            }
        }

        val remaining = (record.lockoutUntilElapsed - now).coerceAtLeast(0L)
        if (remaining == 0L) {
            store.update { current ->
                if (current.lockoutUntilElapsed == record.lockoutUntilElapsed) {
                    current.copy(
                        lockoutUntilElapsed = 0L,
                        lockoutDurationMillis = 0L,
                        lastElapsedRealtime = now,
                        lockoutBootCount = currentBootCount ?: current.lockoutBootCount
                    )
                } else {
                    current
                }
            }
        }
        return PinLockoutStatus(remaining)
    }

    private suspend fun recordWrongAttemptUnlocked(): PinVerificationResult {
        val now = clock.elapsedRealtimeMillis().coerceAtLeast(0L)
        val bootCount = clock.bootCount()
        val updated = store.update { current ->
            val failedAttempts = current.failedAttempts.coerceAtLeast(0) + 1
            if (failedAttempts < LOCKOUT_AFTER_FAILURES) {
                current.copy(
                    failedAttempts = failedAttempts,
                    lastElapsedRealtime = now,
                    lockoutBootCount = bootCount ?: current.lockoutBootCount
                )
            } else {
                val level = current.lockoutLevel.coerceAtLeast(0) + 1
                val duration = lockoutDurationMillis(level)
                current.copy(
                    failedAttempts = failedAttempts,
                    lockoutLevel = level,
                    lockoutUntilElapsed = now + duration,
                    lockoutDurationMillis = duration,
                    lastElapsedRealtime = now,
                    lockoutBootCount = bootCount
                )
            }
        }
        val remaining = (updated.lockoutUntilElapsed - now).coerceAtLeast(0L)
        return if (remaining > 0L) {
            PinVerificationResult.LockedOut(remaining)
        } else {
            PinVerificationResult.Incorrect
        }
    }

    private suspend fun resetFailuresUnlocked() {
        val now = clock.elapsedRealtimeMillis().coerceAtLeast(0L)
        store.update { current ->
            current.copy(
                failedAttempts = 0,
                lockoutLevel = 0,
                lockoutUntilElapsed = 0L,
                lockoutDurationMillis = 0L,
                lastElapsedRealtime = now,
                lockoutBootCount = clock.bootCount()
            )
        }
    }

    private fun hmac(key: SecretKey, salt: ByteArray, pin: String): ByteArray {
        val pinBytes = pin.toByteArray(Charsets.UTF_8)
        val input = ByteBuffer.allocate(HMAC_CONTEXT.size + salt.size + pinBytes.size)
            .put(HMAC_CONTEXT)
            .put(salt)
            .put(pinBytes)
            .array()
        return try {
            Mac.getInstance(HMAC_ALGORITHM).run {
                init(key)
                doFinal(input)
            }
        } finally {
            pinBytes.fill(0)
            input.fill(0)
        }
    }

    private fun lockoutDurationMillis(level: Int): Long {
        val multiplier = 1L shl (level - 1).coerceIn(0, MAX_LOCKOUT_SHIFT)
        return (BASE_LOCKOUT_MILLIS * multiplier).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    private fun String?.decodeHex(): ByteArray? {
        val value = this ?: return null
        if (value.length % 2 != 0 || value.any { it.digitToIntOrNull(16) == null }) return null
        return ByteArray(value.length / 2) { index ->
            val start = index * 2
            value.substring(start, start + 2).toInt(16).toByte()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { byte ->
        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
    }

    private fun String.isValidFourDigitPin(): Boolean =
        length == 4 && all { it in '0'..'9' }

    private companion object {
        const val HMAC_ALGORITHM = "HmacSHA256"
        const val MIN_SALT_BYTES = 16
        const val LOCKOUT_AFTER_FAILURES = 5
        const val BASE_LOCKOUT_MILLIS = 30_000L
        const val MAX_LOCKOUT_MILLIS = 60 * 60 * 1_000L
        const val MAX_LOCKOUT_SHIFT = 12
        val HMAC_CONTEXT = "GebetaBirr app-lock PIN verifier v1\u0000".toByteArray(Charsets.UTF_8)
    }
}
