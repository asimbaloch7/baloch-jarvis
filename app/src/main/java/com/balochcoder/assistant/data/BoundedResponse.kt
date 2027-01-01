package com.balochcoder.assistant.data

import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException

/** Bounds response size and wall time even when a server trickles small chunks. */
internal object BoundedResponse {
    fun read(input: InputStream, maxBytes:Int, deadlineNanos:Long, now:()->Long=System::nanoTime, checkActive:()->Unit={}):ByteArray {
        require(maxBytes in 1..1_000_000)
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            checkActive()
            if(now()>=deadlineNanos)throw SocketTimeoutException("Response exceeded its time budget.")
            val count=input.read(buffer)
            checkActive()
            if(now()>=deadlineNanos)throw SocketTimeoutException("Response exceeded its time budget.")
            if(count<0)break
            if(count==0)throw java.io.IOException("Empty read.")
            if(count>maxBytes-out.size())throw java.io.IOException("Response exceeded its size budget.")
            out.write(buffer,0,count)
        }
        return out.toByteArray()
    }
}
