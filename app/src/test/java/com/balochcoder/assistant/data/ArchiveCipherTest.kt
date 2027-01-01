package com.balochcoder.assistant.data

import org.junit.Assert.*
import org.junit.Test
import javax.crypto.KeyGenerator

class ArchiveCipherTest {
    private val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
    private val aad="jarvis:chat:v1".toByteArray()
    @Test fun roundTripAndFreshNonces(){
        val plain="Persistent chat: سلام".toByteArray()
        val a=ArchiveCipher.encrypt(plain,key,aad)
        val b=ArchiveCipher.encrypt(plain,key,aad)
        assertArrayEquals(plain,ArchiveCipher.decrypt(a,key,aad))
        assertFalse(a.copyOfRange(1,13).contentEquals(b.copyOfRange(1,13)))
        assertFalse(a.contentEquals(b))
    }
    @Test fun ciphertextTamperRejected(){
        val bytes=ArchiveCipher.encrypt("hello".toByteArray(),key,aad)
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        assertThrows(Exception::class.java){ArchiveCipher.decrypt(bytes,key,aad)}
    }
    @Test fun wrongKeyAndBindingRejected(){
        val bytes=ArchiveCipher.encrypt("hello".toByteArray(),key,aad)
        val other=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        assertThrows(Exception::class.java){ArchiveCipher.decrypt(bytes,other,aad)}
        assertThrows(Exception::class.java){ArchiveCipher.decrypt(bytes,key,"other".toByteArray())}
    }
    @Test fun malformedEnvelopeRejected(){
        assertThrows(IllegalArgumentException::class.java){ArchiveCipher.decrypt(ByteArray(3),key,aad)}
        val bytes=ArchiveCipher.encrypt("hello".toByteArray(),key,aad);bytes[0]=2
        assertThrows(IllegalArgumentException::class.java){ArchiveCipher.decrypt(bytes,key,aad)}
    }
}
