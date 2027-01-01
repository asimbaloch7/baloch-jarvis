package com.balochcoder.assistant.domain

/** Deterministic commands only; the language model has no access to this adapter. */
sealed interface SystemCommand {
    enum class Navigation: SystemCommand { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, ASSISTANT, CLOSE_ALL_APPS, CLOSE_ALL_TABS }
    enum class Direction: SystemCommand { UP, DOWN, LEFT, RIGHT }
    data class Tap(val label:String):SystemCommand
    data class Dictate(val text:String):SystemCommand
    data object Help:SystemCommand
    data object Stop:SystemCommand
}

object SystemCommands {
    private val whitespace=Regex("\\s+")
    private val polite=Regex("(?i)^(?:please |hey jarvis[, ]+|hey baloch(?: assistant)?[, ]+|can you |could you )+")
    private val tap=Regex("(?i)^(?:tap|click|press|select|choose) (?:on )?(?:the )?(.+)$")
    private val dictate=Regex("(?i)^(?:type|dictate|enter text) (.+)$")
    private val scroll=Regex("(?i)^(?:scroll|swipe) (up|down|left|right)$")
    private val aliases=buildMap<String,SystemCommand>{
        fun add(c:SystemCommand,vararg names:String){names.forEach{put(it,c)}}
        add(SystemCommand.Navigation.BACK,"back","go back","press back","previous screen","close current screen","back button","go back one page")
        add(SystemCommand.Navigation.HOME,"home","go home","go to home screen","home screen","press home","minimize app","close current app","close this app","exit app")
        add(SystemCommand.Navigation.RECENTS,"recent apps","open recent apps","show recent apps","app switcher","open app switcher","open recents")
        add(SystemCommand.Navigation.NOTIFICATIONS,"show notification shade","open notification shade","open notifications","pull down notifications")
        add(SystemCommand.Navigation.QUICK_SETTINGS,"quick settings","open quick settings","show quick settings","control panel")
        add(SystemCommand.Navigation.ASSISTANT,"return to assistant","open assistant","open baloch assistant","open jarvis","back to assistant","go to assistant")
        add(SystemCommand.Navigation.CLOSE_ALL_APPS,"close all apps","close all tasks","clear recent apps","clear all tasks","close all recent apps","clear recents","close all background apps","clear all recent apps","clear all running apps","close every app","close all running applications","clear all running applications")
        add(SystemCommand.Navigation.CLOSE_ALL_TABS,"close all tabs","close browser tabs","clear all tabs","close all browser tabs","close every tab","clear every tab")
        add(SystemCommand.Help,"help","what can you do","voice commands","show commands","list commands")
        add(SystemCommand.Stop,"stop","stop listening","stop jarvis","end conversation","end session","stop voice","goodbye")
    }
    fun parse(raw:String):SystemCommand?{
        val text=raw.trim().replace(whitespace," ").replace(polite,"").trimEnd('.', '!', '?').replace(Regex("(?i) please$"),"")
        if(text.isBlank()||text.length>1000)return null
        aliases[text.lowercase(java.util.Locale.ROOT)]?.let{return it}
        scroll.matchEntire(text)?.let{return SystemCommand.Direction.valueOf(it.groupValues[1].uppercase(java.util.Locale.ROOT))}
        tap.matchEntire(text)?.groupValues?.get(1)?.trim()?.takeIf{it.length in 1..80 && !it.contains(Regex("(?i)\\band\\b|[;\\n]"))}?.let{return SystemCommand.Tap(it)}
        dictate.matchEntire(text)?.groupValues?.get(1)?.trim()?.takeIf{it.length in 1..500}?.let{return SystemCommand.Dictate(it)}
        return null
    }
    // Exact owner-issued actions that could discard tabs/data or submit content need a fresh confirmation.
    fun requiresConfirmation(command:SystemCommand):Boolean=when(command){
        SystemCommand.Navigation.CLOSE_ALL_APPS,SystemCommand.Navigation.CLOSE_ALL_TABS->true
        is SystemCommand.Tap,is SystemCommand.Dictate->true
        else->false
    }
    fun protectedLabel(label:String):Boolean=Regex("(?i)\\b(password|passcode|pin|otp|verification|verify|biometric|unlock|allow|permission|authorize|install|uninstall|payment|pay|purchase|buy|transfer|checkout|factory reset|reset device|erase all|sign in|log in|login|security|confirm identity)\\b").containsMatchIn(label)
    fun protectedDictation(text:String):Boolean=Regex("(?i)\\b(password|passcode|otp|one.time code|verification code|credit card|card number|private key|api key|recovery phrase)\\b").containsMatchIn(text)
    fun confirmation(text:String):Boolean=text.trim().lowercase().trimEnd('.', '!') in setOf("approve","confirm","yes","yes approve","do it","yes please")
    fun cancellation(text:String):Boolean=text.trim().lowercase().trimEnd('.', '!') in setOf("cancel","no","no thanks","cancel action","don't do it")
}

/** In-memory single pending confirmation; expires quickly and never carries over between sessions. */
class ConfirmationGate(private val timeoutMs:Long=20_000){
    data class Pending(val command:SystemCommand,val at:Long,val scope:String?)
    private var pending:Pending?=null
    fun stage(command:SystemCommand,now:Long,scope:String?=null){pending=Pending(command,now,scope)}
    fun peek(now:Long):Pending?{val p=pending?:return null;if(now-p.at !in 0..timeoutMs){pending=null;return null};return p}
    fun consume(now:Long,currentScope:String?=null):SystemCommand?{val p=peek(now);pending=null;return p?.takeIf{it.scope==null||it.scope==currentScope}?.command}
    fun clear(){pending=null}
}
