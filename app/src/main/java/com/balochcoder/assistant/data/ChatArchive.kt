package com.balochcoder.assistant.data

import android.content.Context
import android.util.AtomicFile
import com.balochcoder.assistant.domain.ChatRetention
import com.balochcoder.assistant.domain.Message
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.crypto.SecretKey

/** A separate authenticated local archive; never shares the API key encryption key. IO only. */
class ChatArchive(context:Context){
    private val app=context.applicationContext
    private val file=AtomicFile(File(app.filesDir,"conversation-v1.enc"))
    private val binding="${app.packageName}:conversation:v1".toByteArray(Charsets.UTF_8)
    private fun key(create:Boolean):SecretKey=PersonalDataKey.get(ALIAS,create)
    fun read():List<Message> = synchronized(lock){
        if(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists())return@synchronized emptyList()
        val bytes=file.openRead().use{ input ->
            val output=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;check(output.size()+n<=ArchiveCipher.MAX_BYTES);output.write(buffer,0,n)}
            output.toByteArray()
        }
        val plain=ArchiveCipher.decrypt(bytes,key(false),binding)
        try{
            val array=JSONArray(String(plain,Charsets.UTF_8))
            check(array.length()<=ChatRetention.MAX_MESSAGES)
            ChatRetention.bound((0 until array.length()).map{array.getJSONObject(it).let{row->Message(row.getBoolean("user"),row.getString("text"))}})
        }finally{plain.fill(0)}
    }
    fun save(rows:List<Message>) = synchronized(lock){
        val arr=JSONArray()
        ChatRetention.bound(rows).forEach{arr.put(JSONObject().put("user",it.user).put("text",it.text))}
        val plain=arr.toString().toByteArray(Charsets.UTF_8)
        val bytes=try{ArchiveCipher.encrypt(plain,key(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists()),binding)}finally{plain.fill(0)}
        val out=file.startWrite()
        try{out.write(bytes);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}
    }
    fun clear() = synchronized(lock){file.delete();check(!file.baseFile.exists())}
    companion object{private val lock=Any();private const val ALIAS="baloch_jarvis_chat_aes_v1"}
}
