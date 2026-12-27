package com.gebetabirr.ethiopia.data.local.datastore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.startCoroutine
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class PinSecurityManagerTest {

    @Test
    fun `correct PIN verifies and wrong PIN is rejected`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("0427", enableLock = true)

        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("0427"))
        assertEquals(PinVerificationResult.Incorrect, fixture.manager.verifyPin("1234"))
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("0427"))
        assertEquals(0, fixture.store.record.failedAttempts)
    }

    @Test
    fun `legacy PIN is removed only after verifier is staged and verified`() = runTest {
        val fixture = Fixture(
            initial = PinSecurityRecord(
                appLockEnabled = true,
                legacyPin = "7319"
            )
        )

        fixture.manager.migrateLegacyPinIfNeeded()

        val saved = fixture.store.record
        assertNull(saved.legacyPin)
        assertNotNull(saved.saltHex)
        assertNotNull(saved.verifierHex)
        assertNull(saved.pendingSaltHex)
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("7319"))
    }

    @Test
    fun `failed legacy verifier readback retains the plaintext value for a safe retry`() = runTest {
        val fixture = Fixture(
            initial = PinSecurityRecord(
                appLockEnabled = true,
                legacyPin = "7319"
            )
        )
        fixture.store.corruptNextPendingVerifierRead = true

        fixture.manager.migrateLegacyPinIfNeeded()

        assertEquals("7319", fixture.store.record.legacyPin)
        assertNull(fixture.store.record.verifierHex)
        assertNotNull(fixture.store.record.pendingVerifierHex)
    }

    @Test
    fun `interrupted legacy migration resumes from staged verifier`() = runTest {
        val fixture = Fixture(
            initial = PinSecurityRecord(
                appLockEnabled = true,
                legacyPin = "5802"
            )
        )
        fixture.store.failNextUpdateAfterWrite = true

        runCatching { fixture.manager.migrateLegacyPinIfNeeded() }
        assertEquals("5802", fixture.store.record.legacyPin)
        assertNotNull(fixture.store.record.pendingVerifierHex)
        assertNull(fixture.store.record.verifierHex)

        val restartedManager = fixture.newManager()
        restartedManager.migrateLegacyPinIfNeeded()

        assertNull(fixture.store.record.legacyPin)
        assertNotNull(fixture.store.record.verifierHex)
        assertNull(fixture.store.record.pendingVerifierHex)
        assertEquals(PinVerificationResult.Verified, restartedManager.verifyPin("5802"))
    }

    @Test
    fun `fifth wrong attempt locks for thirty seconds and persists across process restart`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("2468", enableLock = true)
        repeat(4) { assertEquals(PinVerificationResult.Incorrect, fixture.manager.verifyPin("0000")) }

        val fifth = fixture.manager.verifyPin("0000")
        assertEquals(PinVerificationResult.LockedOut(30_000L), fifth)

        fixture.clock.elapsed += 9_000L
        val restartedManager = fixture.newManager()
        assertEquals(21_000L, restartedManager.lockoutStatus().remainingMillis)
    }

    @Test
    fun `wall clock changes do not shorten the monotonic lockout`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("2468", enableLock = true)
        repeat(5) { fixture.manager.verifyPin("0000") }

        fixture.clock.elapsed += 12_000L
        fixture.clock.wall += 50L * 365 * 24 * 60 * 60 * 1_000L

        assertEquals(18_000L, fixture.manager.lockoutStatus().remainingMillis)
    }

    @Test
    fun `reboot restarts the pending delay instead of trusting wall time`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("2468", enableLock = true)
        repeat(5) { fixture.manager.verifyPin("0000") }
        fixture.clock.boots += 1L
        fixture.clock.elapsed = 2_000L
        fixture.clock.wall -= 20L * 365 * 24 * 60 * 60 * 1_000L

        val restartedManager = fixture.newManager()
        assertEquals(30_000L, restartedManager.lockoutStatus().remainingMillis)
    }

    @Test
    fun `later wrong attempts increase the lockout delay`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("2468", enableLock = true)
        repeat(5) { fixture.manager.verifyPin("0000") }
        fixture.clock.elapsed += 30_000L
        assertEquals(0L, fixture.manager.lockoutStatus().remainingMillis)

        assertEquals(PinVerificationResult.LockedOut(60_000L), fixture.manager.verifyPin("0000"))
    }

    @Test
    fun `changing PIN replaces verifier and old PIN no longer verifies`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("1111", enableLock = true)
        val oldVerifier = fixture.store.record.verifierHex

        fixture.manager.savePin("9876")

        assertNotEquals(oldVerifier, fixture.store.record.verifierHex)
        assertEquals(PinVerificationResult.Incorrect, fixture.manager.verifyPin("1111"))
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("9876"))
        assertTrue(fixture.store.record.appLockEnabled)
    }

    @Test
    fun `disabling lock clears retry state but retains the protected PIN`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("4567", enableLock = true)
        repeat(5) { fixture.manager.verifyPin("0000") }

        fixture.manager.setAppLockEnabled(false)

        assertFalse(fixture.manager.isAppLockEnabled())
        assertTrue(fixture.manager.pinIsSet())
        assertEquals(0L, fixture.manager.lockoutStatus().remainingMillis)
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("4567"))
        fixture.manager.setAppLockEnabled(true)
        assertTrue(fixture.manager.isAppLockEnabled())
    }

    @Test
    fun `biometric success resets PIN lockout without changing the verifier`() = runTest {
        val fixture = Fixture()
        fixture.manager.savePin("1357", enableLock = true)
        val verifier = fixture.store.record.verifierHex
        repeat(5) { fixture.manager.verifyPin("0000") }

        fixture.manager.recordBiometricUnlock()

        assertEquals(0L, fixture.manager.lockoutStatus().remainingMillis)
        assertEquals(verifier, fixture.store.record.verifierHex)
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("1357"))
    }

    @Test
    fun `lost Keystore key keeps app lock and saved verifier intact until recovery`() = runTest {
        val fixture = Fixture(
            initial = PinSecurityRecord(appLockEnabled = true)
        )
        fixture.manager.savePin("3141", enableLock = true)
        val verifier = fixture.store.record.verifierHex
        fixture.keys.key = null

        assertEquals(PinVerificationResult.KeyUnavailable, fixture.manager.verifyPin("3141"))
        assertTrue(fixture.store.record.appLockEnabled)
        assertEquals(verifier, fixture.store.record.verifierHex)

        fixture.manager.savePin("2718", enableLock = true, replaceLostKey = true)
        assertEquals(PinVerificationResult.Verified, fixture.manager.verifyPin("2718"))
        assertEquals(PinVerificationResult.Incorrect, fixture.manager.verifyPin("3141"))
    }

    private class Fixture(
        initial: PinSecurityRecord = PinSecurityRecord()
    ) {
        val store = FakeStore(initial)
        val keys = FakeKeys()
        val clock = FakeClock()
        private val salts = CountingSaltGenerator()
        val manager = newManager()

        fun newManager() = PinSecurityManager(store, keys, clock, salts)
    }

    private class FakeStore(initial: PinSecurityRecord) : PinSecurityStore {
        var record: PinSecurityRecord = initial
        var failNextUpdateAfterWrite: Boolean = false
        var corruptNextPendingVerifierRead: Boolean = false

        override suspend fun read(): PinSecurityRecord {
            if (corruptNextPendingVerifierRead && record.pendingVerifierHex != null) {
                corruptNextPendingVerifierRead = false
                record = record.copy(pendingVerifierHex = "00")
            }
            return record
        }

        override suspend fun update(
            transform: (PinSecurityRecord) -> PinSecurityRecord
        ): PinSecurityRecord {
            record = transform(record)
            if (failNextUpdateAfterWrite) {
                failNextUpdateAfterWrite = false
                throw IllegalStateException("simulated process interruption")
            }
            return record
        }
    }

    private class FakeKeys : PinHmacKeyProvider {
        var key: SecretKey? = null
        private var generations = 0

        override fun existingKey(): SecretKey? = key

        override fun getOrCreateKey(): SecretKey = key ?: newKey()

        override fun replaceKey(): SecretKey = newKey()

        private fun newKey(): SecretKey {
            generations++
            return SecretKeySpec(ByteArray(32) { index -> (generations * 17 + index).toByte() }, "HmacSHA256")
                .also { key = it }
        }
    }

    private class FakeClock : PinMonotonicClock {
        var elapsed: Long = 100_000L
        var boots: Long = 4L
        var wall: Long = 1_700_000_000_000L

        override fun elapsedRealtimeMillis(): Long = elapsed
        override fun bootCount(): Long = boots
    }

    private class CountingSaltGenerator : PinSaltGenerator {
        private var count = 0
        override fun newSalt(): ByteArray {
            count++
            return ByteArray(16) { index -> (count * 13 + index).toByte() }
        }
    }

    /** Minimal suspend runner; the manager tests require no Android or coroutine dispatcher. */
    private fun <T> runTest(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : kotlin.coroutines.Continuation<T> {
            override val context = kotlin.coroutines.EmptyCoroutineContext
            override fun resumeWith(resume: Result<T>) {
                result = resume
            }
        })
        return checkNotNull(result).getOrThrow()
    }
}
