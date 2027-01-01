package com.balochcoder.assistant.domain

import java.util.Locale

/** Resolve only installed, launcher-visible apps. Canonical aliases never select a different ambiguous app. */
object AppTargetPolicy {
    data class Candidate(val label:String,val pkg:String)
    private fun key(s:String)=s.trim().lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"),"")
    private val aliases=mapOf(
        "whatsappmessenger" to "whatsapp", "whatsapponphone" to "whatsapp", "wa" to "whatsapp",
        "whatsappbusiness" to "whatsappbusiness", "wabusiness" to "whatsappbusiness",
        "fb" to "facebook", "fblite" to "facebooklite",
        "googlechrome" to "chrome", "samsunginternet" to "internet"
    )
    private val known=mapOf(
        "facebook" to listOf("com.facebook.katana","com.facebook.lite"),
        "facebooklite" to listOf("com.facebook.lite"),
        "whatsapp" to listOf("com.whatsapp"),
        "whatsappbusiness" to listOf("com.whatsapp.w4b"),
        "instagram" to listOf("com.instagram.android"),
        "messenger" to listOf("com.facebook.orca","com.facebook.mlite"),
        "youtube" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "internet" to listOf("com.sec.android.app.sbrowser"),
        "telegram" to listOf("org.telegram.messenger")
    )
    /** "Whats App" is the app's name, not a generic trailing word to remove. */
    fun cleanName(name:String):String {
        val trimmed=name.trim().replace(Regex("(?i)^the "),"")
        return if(key(trimmed)=="whatsapp")trimmed else trimmed.replace(Regex("(?i) app$"),"").trim()
    }
    fun resolve(name:String,candidates:List<Candidate>):String? {
        val raw=key(cleanName(name))
        val target=aliases[raw]?:raw
        if(target.isBlank())return null
        // Prefer canonical package for well-known apps, but only if present in launcher catalog.
        val exact=candidates.filter{key(it.label)==target}.map{it.pkg}.distinct()
        if(exact.size>1)return null
        val official=known[target]?.firstOrNull{pkg->candidates.any{it.pkg==pkg}}
        if(official!=null)return official
        return exact.singleOrNull()
    }
}
