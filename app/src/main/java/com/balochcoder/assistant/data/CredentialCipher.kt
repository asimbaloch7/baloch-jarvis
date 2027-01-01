package com.balochcoder.assistant.data

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Versioned authenticated ciphertext: v1:<nonce>:<ciphertext+tag>. Never persists plaintext. */
internal object CredentialCipher {
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val MAX_KEY_LENGTH = 1024
    private const val TAG_BITS = 128

    fun validCredential(value: String): Boolean =
        value.isNotBlank() && value.length <= MAX_KEY_LENGTH && value.all { it in '!'..'~' }

    fun encrypt(value: String, key: SecretKey, binding: String): String {
        require(validCredential(value)) { "Enter a valid API key." }
        val cipher = Cipher.getInstance(ALGORITHM)
        // A fresh provider-generated IV per encryption; AndroidKeyStore enforces randomized encryption.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
        val plaintext = value.toByteArray(Charsets.UTF_8)
        try {
            val encoder = Base64.getEncoder()
            return "v1:${encoder.encodeToString(cipher.iv)}:${encoder.encodeToString(cipher.doFinal(plaintext))}"
        } finally {
            plaintext.fill(0)
        }
    }

    fun decrypt(record: String, key: SecretKey, binding: String): String {
        require(record.length <= 4096) { "Invalid credential record." }
        val parts = record.split(':')
        require(parts.size == 3 && parts[0] == "v1") { "Invalid credential record." }
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(parts[1])
        val ciphertext = decoder.decode(parts[2])
        require(iv.size == 12 && ciphertext.size in 17..(MAX_KEY_LENGTH + 16)) { "Invalid credential record." }
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
        val plaintext = cipher.doFinal(ciphertext)
        try {
            return String(plaintext, Charsets.UTF_8).also {
                require(validCredential(it)) { "Invalid credential record." }
            }
        } finally {
            plaintext.fill(0)
        }
    }
}
