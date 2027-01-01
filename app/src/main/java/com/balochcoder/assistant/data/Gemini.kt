package com.balochcoder.assistant.data

import com.balochcoder.assistant.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.time.LocalDateTime
import java.time.ZoneId

/** Personal BYOK integration. The credential is obtained from encrypted device-local storage per request. Only explicitly submitted text is sent. */
class Gemini {
    suspend fun plan(text: String, key: String, model: String, history: List<Pair<String,String>> = emptyList()): Plan {
        val caller=currentCoroutineContext()
        return runInterruptible(Dispatchers.IO) {
        caller.ensureActive()
        val deadline=System.nanoTime()+60_000_000_000L
        if(!CredentialCipher.validCredential(key))throw CloudInputException()
        if(!model.matches(Regex("[A-Za-z0-9._-]{1,100}")))throw CloudInputException(true)
        val system = """You are a personal assistant. Return ONE JSON object with tool, title, body, project, due.
Allowed tools: TASK, REMINDER, MEMORY, PROJECT, CONTENT, FOLLOW_UP, OPEN, ANSWER.
For reminder use due as local ISO date-time yyyy-MM-dd'T'HH:mm; otherwise due is null.
Local time now: ${LocalDateTime.now()}; time zone: ${ZoneId.systemDefault()}.
OPEN only supports Settings, Wi-Fi, Bluetooth, Display, Camera, Calculator, Calendar, GitHub, Baloch Coder, Browser.
CONTENT and FOLLOW_UP must contain a useful draft in body, never send anything.
When answering a voice conversation, use short natural conversational replies and consider the earlier cloud conversation turns. Do not claim an action was performed. For ambiguous or unsupported requests return ANSWER with helpful text in title/body.
Do not request passwords or secrets. Never output executable code as a tool action."""
        fun turn(role:String,value:String)=JSONObject().put("role",role).put("parts",JSONArray().put(JSONObject().put("text",value)))
        val turns=JSONArray()
        history.takeLast(6).forEach{(user,answer)->turns.put(turn("user",user.take(2500)));turns.put(turn("model",answer.take(2500)))}
        turns.put(turn("user",text.take(12000)))
        val content = JSONObject().put("systemInstruction",JSONObject().put("parts",JSONArray().put(JSONObject().put("text",system))))
            .put("contents",turns)
            .put("generationConfig",JSONObject().put("responseMimeType","application/json").put("temperature",0.3).put("maxOutputTokens",1800))
        val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects=false;conn.useCaches=false;conn.connectTimeout=12000;conn.readTimeout=20000
            conn.requestMethod="POST";conn.doOutput=true
            conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("x-goog-api-key",key)
            caller.ensureActive()
            val request=content.toString().toByteArray(Charsets.UTF_8)
            try { conn.setFixedLengthStreamingMode(request.size);conn.outputStream.use { it.write(request) } } finally { request.fill(0) }
            val status=conn.responseCode
            if(status !in 200..299)throw CloudHttpException(status)
            val bytes=conn.inputStream.use { input -> BoundedResponse.read(input,1_000_000,deadline,checkActive={caller.ensureActive()}) }
            caller.ensureActive()
            val answer=JSONObject(String(bytes,Charsets.UTF_8)).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            val raw=(0 until answer.length()).map{answer.getJSONObject(it)}.filter{!it.optBoolean("thought")}.joinToString(""){it.optString("text")}
            val json=JSONObject(raw)
            val tool=Tool.valueOf(json.getString("tool").uppercase())
            val due=if(tool==Tool.REMINDER) LocalDateTime.parse(json.getString("due")).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else null
            val result=Plan(tool,json.optString("title").take(300),json.optString("body").take(12000),json.optString("project").take(160),due)
            CloudPlanPolicy.validate(result)?.let { error("Invalid proposed action.") }
            result
        } finally { conn.disconnect() }
        }
    }
}
