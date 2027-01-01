package com.balochcoder.assistant.data
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Authenticated encrypted envelope; tested with a JVM key, AndroidKeyStore supplies device key in production. */
internal object ArchiveCipher{
    const val MAX_BYTES=8_000_000
    fun encrypt(plain:ByteArray,key:SecretKey,binding:ByteArray):ByteArray{
        require(plain.size<=MAX_BYTES-29)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(binding)
        check(cipher.iv.size==12)
        return byteArrayOf(1)+cipher.iv+cipher.doFinal(plain)
    }
    fun decrypt(bytes:ByteArray,key:SecretKey,binding:ByteArray):ByteArray{
        require(bytes.size in 29..MAX_BYTES&&bytes[0]==1.toByte())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(1,13)))
        cipher.updateAAD(binding)
        return cipher.doFinal(bytes,13,bytes.size-13)
    }
}
