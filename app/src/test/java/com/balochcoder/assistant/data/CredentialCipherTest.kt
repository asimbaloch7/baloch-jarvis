package com.balochcoder.assistant.data

import java.util.Base64
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class CredentialCipherTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val binding = "test:gemini:v1"
    private val fakeValue = "test-only-secret-example-not-a-real-api-key"

    @Test fun authenticatedCiphertextRoundTripsWithoutPlaintext() {
        val record = CredentialCipher.encrypt(fakeValue,key,binding)
        assertFalse(record.contains(fakeValue))
        assertEquals(fakeValue,CredentialCipher.decrypt(record,key,binding))
    }

    @Test fun everySaveUsesUniqueNonceAndCiphertext() {
        val first = CredentialCipher.encrypt(fakeValue,key,binding)
        val second = CredentialCipher.encrypt(fakeValue,key,binding)
        assertNotEquals(first.split(':')[1],second.split(':')[1])
        assertNotEquals(first,second)
        assertEquals(fakeValue,CredentialCipher.decrypt(second,key,binding))
    }

    @Test fun tamperedCiphertextIsRejected() {
        val fields = CredentialCipher.encrypt(fakeValue,key,binding).split(':').toMutableList()
        val bytes=Base64.getDecoder().decode(fields[2]); bytes[0]=(bytes[0].toInt() xor 1).toByte()
        fields[2]=Base64.getEncoder().encodeToString(bytes)
        assertThrows(Exception::class.java) { CredentialCipher.decrypt(fields.joinToString(":"),key,binding) }
    }

    @Test fun differentBindingIsRejected() {
        val record=CredentialCipher.encrypt(fakeValue,key,binding)
        assertThrows(Exception::class.java) { CredentialCipher.decrypt(record,key,"other-app:other-credential") }
    }

    @Test fun wrongKeyIsRejected() {
        val record=CredentialCipher.encrypt(fakeValue,key,binding)
        val differentKey=KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertThrows(Exception::class.java) { CredentialCipher.decrypt(record,differentKey,binding) }
    }

    @Test fun corruptAndUnknownVersionRecordsAreRejected() {
        assertThrows(Exception::class.java) { CredentialCipher.decrypt("v0:anything:anything",key,binding) }
        assertThrows(Exception::class.java) { CredentialCipher.decrypt("v1:invalid:bad",key,binding) }
    }

    @Test fun inputValidationRejectsBlankWhitespaceAndOversize() {
        assertFalse(CredentialCipher.validCredential(""))
        assertFalse(CredentialCipher.validCredential("with spaces"))
        assertFalse(CredentialCipher.validCredential("x".repeat(1025)))
        assertTrue(CredentialCipher.validCredential(fakeValue))
    }
}
