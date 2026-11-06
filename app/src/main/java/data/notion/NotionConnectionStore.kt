package com.gebetabirr.ethiopia.data.notion

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** A Notion API token and database reference; never log or expose the token to the UI. */
data class NotionConnection(
    val token: String,
    val databaseId: String,
    val dataSourceId: String,
    val pairOptions: List<String>,
    val strategyOptions: List<String>,
    val psychologyOptions: List<String>
)

/** Stores the user-created Notion integration token encrypted with a non-exportable Keystore key. */
@Singleton
class NotionConnectionStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun save(connection: NotionConnection) {
        val json = JSONObject()
            .put("token", connection.token)
            .put("databaseId", connection.databaseId)
            .put("dataSourceId", connection.dataSourceId)
            .put("pairOptions", connection.pairOptions.toJsonArray())
            .put("strategyOptions", connection.strategyOptions.toJsonArray())
            .put("psychologyOptions", connection.psychologyOptions.toJsonArray())
            .toString()
        val encrypted = encrypt(json.toByteArray(Charsets.UTF_8))
        check(
            preferences.edit()
                .putString(CONNECTION_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(LAST_DATABASE_ID_KEY, connection.databaseId)
                .commit()
        ) { "Could not save the encrypted Notion connection on this device." }
    }

    @Synchronized
    fun get(): NotionConnection? {
        val encoded = preferences.getString(CONNECTION_KEY, null) ?: return null
        return runCatching {
            val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
            val json = JSONObject(String(decrypt(encrypted), Charsets.UTF_8))
            NotionConnection(
                token = json.getString("token"),
                databaseId = json.getString("databaseId"),
                dataSourceId = json.getString("dataSourceId"),
                pairOptions = json.optJSONArray("pairOptions").toStringList(),
                strategyOptions = json.optJSONArray("strategyOptions").toStringList(),
                psychologyOptions = json.optJSONArray("psychologyOptions").toStringList()
            )
        }.getOrNull()
    }

    @Synchronized
    fun knownDatabaseId(): String? = preferences.getString(LAST_DATABASE_ID_KEY, null)

    @Synchronized
    fun remove() {
        // Keep only the non-secret database ID so a later connection to another DB can reset links.
        preferences.edit().remove(CONNECTION_KEY).commit()
    }

    private fun encrypt(plainText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(ASSOCIATED_DATA)
        val ciphertext = cipher.doFinal(plainText)
        val iv = cipher.iv
        return ByteBuffer.allocate(Int.SIZE_BYTES + iv.size + ciphertext.size)
            .putInt(iv.size)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    private fun decrypt(encrypted: ByteArray): ByteArray {
        val buffer = ByteBuffer.wrap(encrypted)
        require(buffer.remaining() >= Int.SIZE_BYTES)
        val ivLength = buffer.int
        require(ivLength in MIN_IV_BYTES..MAX_IV_BYTES && buffer.remaining() > ivLength)
        val iv = ByteArray(ivLength).also { buffer.get(it) }
        val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(ASSOCIATED_DATA)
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

    private fun List<String>.toJsonArray(): JSONArray = JSONArray().also { array ->
        forEach { value -> array.put(value) }
    }

    private fun JSONArray?.toStringList(): List<String> {
        val array = this ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optString(index).takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "notion_trade_journal_connection"
        const val CONNECTION_KEY = "encrypted_connection_v1"
        const val LAST_DATABASE_ID_KEY = "last_database_id"
        const val KEY_ALIAS = "notion_trade_journal_aes_gcm_v1"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val MIN_IV_BYTES = 12
        const val MAX_IV_BYTES = 16
        val ASSOCIATED_DATA = "notion_trade_journal_connection_v1".toByteArray(Charsets.UTF_8)
    }
}
