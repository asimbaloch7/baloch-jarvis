package com.balochcoder.assistant.data

import com.balochcoder.assistant.domain.RepoRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class RepoSummary(val repo:RepoRef,val description:String,val branch:String,val stars:Int,val forks:Int,val openItems:Int,val updated:String){
    fun summary()="${repo.slug}\n${description.ifBlank{"No description"}}\nDefault branch: $branch · $stars stars · $forks forks\nOpen issues and PRs: $openItems · Updated: $updated"
}
class GitHubClient {
    suspend fun fetch(repo:RepoRef):RepoSummary {
        val caller=currentCoroutineContext()
        return runInterruptible(Dispatchers.IO){
        caller.ensureActive()
        val deadline=System.nanoTime()+25_000_000_000L
        require(RepoRef.parse(repo.slug)==repo)
        val conn=URL("https://api.github.com/repos/${repo.slug}").openConnection() as HttpsURLConnection
        try{
            conn.instanceFollowRedirects=false;conn.useCaches=false;conn.connectTimeout=8000;conn.readTimeout=8000
            conn.setRequestProperty("Accept","application/vnd.github+json");conn.setRequestProperty("User-Agent","Baloch-Jarvis-Android")
            val status=conn.responseCode
            if(status!=200)error(when(status){403,429->"GitHub rate limit or access restriction. Try later.";404->"Repository not found or private. Use a public repository.";else->"GitHub request failed (HTTP $status)."})
            val bytes=conn.inputStream.use { BoundedResponse.read(it,512_000,deadline,checkActive={caller.ensureActive()}) }
            caller.ensureActive()
            val data=JSONObject(String(bytes,Charsets.UTF_8))
            RepoSummary(repo,data.optString("description","").take(300).takeUnless{it=="null"}.orEmpty(),data.optString("default_branch").take(100),data.optInt("stargazers_count"),data.optInt("forks_count"),data.optInt("open_issues_count"),data.optString("updated_at").take(10))
        }finally{conn.disconnect()}
        }
    }
}
