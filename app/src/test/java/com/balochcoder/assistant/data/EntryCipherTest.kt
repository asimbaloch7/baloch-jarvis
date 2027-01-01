package com.balochcoder.assistant.data

import com.balochcoder.assistant.domain.Kind
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.KeyGenerator
import java.util.Base64

class EntryCipherTest {
    private val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
    private val pkg="com.balochcoder.assistant.jarvis"
    private val fields=EntryCipher.Fields("Private task: سلام","Personal notes 🔒","Waha Green")

    @Test fun unicodeRoundTrip(){
        val enc=EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK)
        assertEquals(fields,EntryCipher.decrypt(enc,key,pkg,42,Kind.TASK))
        assertFalse(enc.contains(fields.title))
        assertFalse(enc.contains(fields.body))
        assertFalse(enc.contains(fields.project))
    }
    @Test fun freshNonceForIdenticalData(){
        assertNotEquals(EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK),EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK))
    }
    @Test fun swappedRowsKindsAndPackagesRejected(){
        val enc=EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK)
        assertThrows(Exception::class.java){EntryCipher.decrypt(enc,key,pkg,43,Kind.TASK)}
        assertThrows(Exception::class.java){EntryCipher.decrypt(enc,key,pkg,42,Kind.MEMORY)}
        assertThrows(Exception::class.java){EntryCipher.decrypt(enc,key,"other.app",42,Kind.TASK)}
    }
    @Test fun tamperedCiphertextRejected(){
        val enc=EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK)
        val bytes=Base64.getDecoder().decode(enc.substring(3))
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        val corrupt="v2:"+Base64.getEncoder().encodeToString(bytes)
        assertThrows(Exception::class.java){EntryCipher.decrypt(corrupt,key,pkg,42,Kind.TASK)}
    }
    @Test fun missingOrWrongKeyDoesNotFallbackToPlaintext(){
        val enc=EntryCipher.encrypt(fields,key,pkg,42,Kind.TASK)
        val wrong=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        assertThrows(Exception::class.java){EntryCipher.decrypt(enc,wrong,pkg,42,Kind.TASK)}
        assertThrows(Exception::class.java){EntryCipher.decrypt("legacy plaintext",key,pkg,42,Kind.TASK)}
    }
    @Test fun maximumSupportedRecordRoundTrip(){
        val huge=EntryCipher.Fields("a".repeat(300),"😀".repeat(6000),"ب".repeat(160))
        assertEquals(huge,EntryCipher.decrypt(EntryCipher.encrypt(huge,key,pkg,99,Kind.CONTENT),key,pkg,99,Kind.CONTENT))
    }
    @Test fun oversizedRecordRejected(){
        assertThrows(IllegalArgumentException::class.java){EntryCipher.encrypt(EntryCipher.Fields("a","b".repeat(48001),""),key,pkg,1,Kind.MEMORY)}
        assertThrows(IllegalArgumentException::class.java){EntryCipher.decrypt("v2:"+"a".repeat(100001),key,pkg,1,Kind.MEMORY)}
    }
}
