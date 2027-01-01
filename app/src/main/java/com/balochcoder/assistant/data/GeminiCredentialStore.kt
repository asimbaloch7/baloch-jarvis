package com.balochcoder.assistant.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

enum class CredentialState { LOADING, MISSING, SAVED, UNAVAILABLE }

/** App-private authenticated encryption with a non-exportable AndroidKeystore key.
 * Calls are serialized and should run on Dispatchers.IO. No plaintext fallback, logging, or backup.
 */
class GeminiCredentialStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("jarvis_credentials", Context.MODE_PRIVATE)
    private val binding = "${app.packageName}:gemini-api-key:v1"

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun existingKey(store: KeyStore): SecretKey? = store.getKey(ALIAS, null) as? SecretKey

    private fun keyForWrite(): SecretKey {
        val store = keyStore()
        existingKey(store)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    @Synchronized
    fun state(): CredentialState = try {
        if (!prefs.contains(RECORD)) CredentialState.MISSING
        else if (read() != null) CredentialState.SAVED
        else CredentialState.UNAVAILABLE
    } catch (_: Exception) {
        CredentialState.UNAVAILABLE
    }

    @Synchronized
    fun read(): String? {
        val record = prefs.getString(RECORD, null) ?: return null
        val key = existingKey(keyStore()) ?: error("Stored credential is unavailable. Replace or remove it in Settings.")
        return CredentialCipher.decrypt(record, key, binding)
    }

    /** Save uses one synchronous preferences commit. Existing ciphertext is not removed before replacement. */
    @Synchronized
    fun save(value: String) {
        val record = CredentialCipher.encrypt(value, keyForWrite(), binding)
        check(prefs.edit().putString(RECORD, record).commit()) { "Could not save credential." }
    }

    @Synchronized
    fun remove() {
        // Remove encrypted API key first; never regenerate an encryption key during removal.
        check(prefs.edit().remove(RECORD).commit()) { "Could not remove credential." }
        // An unused encryption key is harmless if the platform refuses to delete it.
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    companion object {
        private const val ALIAS = "baloch_jarvis_gemini_aes_v1"
        private const val RECORD = "gemini_api_key_encrypted_v1"
    }
}
