package com.gebetabirr.ethiopia.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Stores exchange API credentials encrypted with a non-exportable Android Keystore key. */
@Singleton
class CryptoApiCredentialStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun save(exchange: CryptoExchange, credentials: CryptoApiCredentials) {
        val json = JSONObject()
            .put("apiKey", credentials.apiKey)
            .put("apiSecret", credentials.apiSecret)
            .put("passphrase", credentials.passphrase.orEmpty())
            .toString()
        val encrypted = encrypt(json.toByteArray(Charsets.UTF_8), exchange.code)
        check(preferences.edit().putString(exchange.code, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit()) {
            "Could not save encrypted exchange credentials on this device."
        }
    }

    @Synchronized
    fun get(exchange: CryptoExchange): CryptoApiCredentials? {
        val encoded = preferences.getString(exchange.code, null) ?: return null
        return runCatching {
            val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
            val json = JSONObject(String(decrypt(encrypted, exchange.code), Charsets.UTF_8))
            CryptoApiCredentials(
                apiKey = json.getString("apiKey"),
                apiSecret = json.getString("apiSecret"),
                passphrase = json.optString("passphrase").takeIf(String::isNotBlank)
            )
        }.getOrNull()
    }

    @Synchronized
    fun connectedExchanges(): Set<CryptoExchange> = preferences.all.keys
        .mapNotNull { code -> CryptoExchange.entries.firstOrNull { it.code == code } }
        .toSet()

    @Synchronized
    fun remove(exchange: CryptoExchange) {
        preferences.edit().remove(exchange.code).commit()
    }

    private fun encrypt(plainText: ByteArray, exchangeCode: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(exchangeCode.toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plainText)
        val iv = cipher.iv
        return ByteBuffer.allocate(Int.SIZE_BYTES + iv.size + ciphertext.size)
            .putInt(iv.size)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    private fun decrypt(encrypted: ByteArray, exchangeCode: String): ByteArray {
        val buffer = ByteBuffer.wrap(encrypted)
        require(buffer.remaining() >= Int.SIZE_BYTES)
        val ivLength = buffer.int
        require(ivLength in MIN_IV_BYTES..MAX_IV_BYTES && buffer.remaining() > ivLength)
        val iv = ByteArray(ivLength).also { buffer.get(it) }
        val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(exchangeCode.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "crypto_exchange_credentials"
        const val KEY_ALIAS = "crypto_exchange_credentials_aes_gcm_v1"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val MIN_IV_BYTES = 12
        const val MAX_IV_BYTES = 16
    }
}
