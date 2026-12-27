package com.gebetabirr.ethiopia.data.local.datastore

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** HMAC key provider backed by the non-exportable Android Keystore (available since API 23). */
internal class AndroidKeyStorePinHmacKeyProvider : PinHmacKeyProvider {
    override fun existingKey(): SecretKey? {
        val keyStore = loadKeyStore()
        if (!keyStore.containsAlias(KEY_ALIAS)) return null
        val key = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("PIN Keystore entry is not an HMAC key")
        if (key.encoded != null) {
            throw IllegalStateException("PIN HMAC key must be non-exportable")
        }
        return key
    }

    override fun getOrCreateKey(): SecretKey = existingKey() ?: generateKey()

    override fun replaceKey(): SecretKey {
        loadKeyStore().deleteEntry(KEY_ALIAS)
        return generateKey()
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setKeySize(256)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        return generator.generateKey().also { key ->
            check(key.encoded == null) { "PIN HMAC key must be non-exportable" }
        }
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
        load(null)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "com.gebetabirr.ethiopia.app_lock.pin_hmac.v1"
    }
}

/** Monotonic time plus the system boot counter; wall-clock time is intentionally never consulted. */
internal class AndroidPinMonotonicClock(
    private val context: Context
) : PinMonotonicClock {
    override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Long? = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            .takeIf { it >= 0 }
            ?.toLong()
    }.getOrNull()
}
