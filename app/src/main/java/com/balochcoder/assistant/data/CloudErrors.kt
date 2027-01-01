package com.balochcoder.assistant.data

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Never pass provider response bodies, URLs, headers, or parser exception details to chat/logs. */
internal class CloudHttpException(val status:Int):Exception()
internal class CloudInputException(val invalidModel:Boolean=false):Exception()
internal object CloudErrors {
    fun message(error:Throwable):String=when(error){
        is CloudHttpException->when(error.status){
            400->"HTTP 400. Check the request or model settings."
            401,403->"HTTP ${error.status}. Check the API key and project access."
            404->"HTTP 404. Model unavailable for this API project. Change the model in Settings."
            429->"HTTP 429. Quota or rate limit reached. Try later."
            in 500..599->"HTTP ${error.status}. Gemini is temporarily unavailable."
            else->"HTTP ${error.status}. The request was not accepted."
        }
        is CloudInputException->if(error.invalidModel)"Invalid Gemini model ID." else "A saved Gemini key is required."
        is SocketTimeoutException->"Connection or response timed out. Try again."
        is UnknownHostException->"Could not reach the AI provider. Check your connection."
        is SSLException->"TLS connection could not be verified. No insecure fallback."
        else->"The AI provider returned an invalid response or the connection failed. Try again."
    }
}
