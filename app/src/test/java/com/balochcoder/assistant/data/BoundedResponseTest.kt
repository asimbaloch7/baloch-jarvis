package com.balochcoder.assistant.data

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException

class BoundedResponseTest {
    @Test fun acceptsExactLimit(){val data=ByteArray(8193){(it%251).toByte()};assertArrayEquals(data,BoundedResponse.read(ByteArrayInputStream(data),data.size,100,{0}))}
    @Test fun rejectsOversizedResponse(){assertThrows(IOException::class.java){BoundedResponse.read(ByteArrayInputStream(ByteArray(8193)),8192,100,{0})}}
    @Test fun deadlineCheckedBeforeAndAfterRead(){
        var tick=0L
        assertThrows(SocketTimeoutException::class.java){BoundedResponse.read(ByteArrayInputStream(byteArrayOf(1)),10,1,{tick++})}
    }
    @Test fun cancellationStopsRead(){assertThrows(CancellationException::class.java){BoundedResponse.read(ByteArrayInputStream(byteArrayOf(1)),10,100,{0},{throw CancellationException()})}}
    @Test fun errorsDoNotEchoPrivateData(){
        assertFalse(CloudErrors.message(IllegalArgumentException("my-secret-token")).contains("my-secret-token"))
        assertTrue(CloudErrors.message(CloudHttpException(404)).contains("404"))
        assertTrue(CloudErrors.message(CloudHttpException(429)).contains("Quota"))
    }
}
