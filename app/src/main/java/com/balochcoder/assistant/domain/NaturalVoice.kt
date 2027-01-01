package com.balochcoder.assistant.domain

import java.util.Locale

/** Capability vocabulary, not executable model code. App names and queries are always data. */
sealed interface VoiceAction {
    data class Open(val app:String):VoiceAction
    data class Search(val app:String?,val query:String):VoiceAction
    data class OpenSearch(val app:String?):VoiceAction
    data class Select(val label:String):VoiceAction
    enum class Navigate:VoiceAction { HOME, BACK, ASSISTANT, RECENTS }
    enum class Scroll:VoiceAction { UP, DOWN, LEFT, RIGHT }
}
data class VoicePlan(val actions:List<VoiceAction>) {
    fun preview():String = actions.joinToString(". "){when(it){
        is VoiceAction.Open->"Open ${it.app}"
        is VoiceAction.Search->"Search ${it.app ?: "the current app"} for ${it.query}"
        is VoiceAction.OpenSearch->"Open search in ${it.app ?: "the current app"}"
        is VoiceAction.Select->"Activate ${it.label}"
        is VoiceAction.Navigate->when(it){VoiceAction.Navigate.HOME->"Go home";VoiceAction.Navigate.BACK->"Go back";VoiceAction.Navigate.ASSISTANT->"Return to Jarvis";VoiceAction.Navigate.RECENTS->"Show recent apps"}
        is VoiceAction.Scroll->"Scroll ${it.name.lowercase(Locale.ROOT)}"
    }}
}

/** Local interpretation for common natural requests. Full-string matching; no substring dispatch. */
object NaturalVoice {
    private val polite=Regex("(?i)^(?:(?:please|hey jarvis|jarvis|can you|could you|would you|i want you to)[, ]+)+")
    private val open="(?:open|launch|start|switch(?: over)? to|go to|bring up|take me to)"
    private val search="(?:search(?: for)?|look for|look up|find)"
    private val web=mapOf("google" to DeviceCommand.Engine.GOOGLE,"web" to DeviceCommand.Engine.GOOGLE,"internet" to DeviceCommand.Engine.GOOGLE,"browser" to DeviceCommand.Engine.GOOGLE,"chrome" to DeviceCommand.Engine.GOOGLE,"youtube" to DeviceCommand.Engine.YOUTUBE,"maps" to DeviceCommand.Engine.MAPS,"google maps" to DeviceCommand.Engine.MAPS)
    fun webEngine(name:String?)=web[name?.lowercase(Locale.ROOT)]
    private fun appName(raw:String):String = AppTargetPolicy.cleanName(raw)
    private fun candidate(vararg steps:VoiceAction)=VoicePlan(steps.toList()).takeIf{VoicePlanPolicy.valid(it)}
    fun parse(raw:String,hasSearchableApp:Boolean=false):VoicePlan? {
        if(raw.length>1000||raw.any{it.isISOControl()})return null
        parseOne(raw,hasSearchableApp)?.let{return it}
        val parts=raw.trim().split(Regex("(?i)\\s*(?:,\\s*)?\\s+(?:and then|then|and(?=\\s+(?:open|launch|switch to|go home|go back|return to|leave|exit|scroll|swipe|tap|click|press|select|find|search)\\b))\\s+"))
        if(parts.size !in 2..4)return null
        val actions=mutableListOf<VoiceAction>()
        for(part in parts){
            val p=parseOne(part,actions.any{it is VoiceAction.Open}||hasSearchableApp)?.actions?.singleOrNull()?:when(SystemCommands.parse(part)){
                SystemCommand.Navigation.HOME->VoiceAction.Navigate.HOME
                SystemCommand.Navigation.BACK->VoiceAction.Navigate.BACK
                SystemCommand.Navigation.ASSISTANT->VoiceAction.Navigate.ASSISTANT
                SystemCommand.Navigation.RECENTS->VoiceAction.Navigate.RECENTS
                is SystemCommand.Direction->VoiceAction.Scroll.valueOf(SystemCommands.parse(part).let{(it as SystemCommand.Direction).name})
                is SystemCommand.Tap->return null // Generic label selection must pass parseOne.
                else->when(val device=DeviceCommands.parse(part)){
                    is DeviceCommand.Open->VoiceAction.Open(device.app)
                    else->return null
                }
            }
            actions+=p
        }
        return VoicePlan(actions).takeIf(VoicePlanPolicy::valid)
    }
    private fun parseOne(raw:String,hasSearchableApp:Boolean):VoicePlan? {
        if(raw.length>1000||raw.any{it.isISOControl()})return null
        val t=raw.trim().replace(Regex("\\s+")," ").replace(polite,"").trimEnd('.','?','!').replace(Regex("(?i) please$"),"").trim()
        if(t.isBlank())return null
        fun match(pattern:String)=Regex("(?i)^$pattern$").matchEntire(t)?.groupValues
        fun query(app:String?,q:String)=candidate(VoiceAction.Search(app?.let(::appName),q.trim()))
        // Opening search is a distinct action from entering a query. Do not guess a composer.
        match("$open (.+?) (?:and then|and|then) (?:tap|click|open|select|press) (?:on )?(?:the )?search(?: (?:bar|box|icon|button|field))?")?.let{
            return candidate(VoiceAction.OpenSearch(appName(it[1])))
        }
        match("(?:open|show|tap|click|press|select) (?:on )?(?:the )?search(?: (?:bar|box|icon|button|field))? (?:in|on|inside) (.+)")?.let{
            return candidate(VoiceAction.OpenSearch(appName(it[1])))
        }
        match("(?:open|show|tap|click|press|select) (?:on )?(?:the )?search(?: (?:bar|box|icon|button|field))?")?.let{
            return if(hasSearchableApp)candidate(VoiceAction.OpenSearch(null)) else null
        }
        // Longer requests precede single-step intents. Repeated app name must match.
        match("$open (.+?) (?:and then|and|then) (?:inside|in|on) (.+?) $search (.+)")?.let{
            if(!appName(it[1]).replace(" ","").equals(appName(it[2]).replace(" ",""),true))return null
            return query(it[1],it[3])
        }
        match("$open (.+?) (?:and then|and|then) (?:there )?$search (.+)")?.let{return query(it[1],it[2])}
        match("(?:inside|in|on) (.+?) $search (.+)")?.let{return query(it[1],it[2])}
        match("(?:search|look) (?:here|in this app)(?: for)? (.+)")?.let{return query(null,it[1])}
        match("search (?:in |inside |on )?(.+?) for (.+)")?.let{return query(it[1],it[2])}
        match("$search (.+?) (?:in|inside|on) (.+)")?.let{return query(it[2],it[1])}
        match("(?:get (?:me )?out of|get (?:me )?out from|go out of|go out from|exit from|leave|exit|close|minimize) (.+)")?.let{
            // Do not reinterpret destructive bulk operations, commands joined with conjunctions, or tab controls.
            val name=it[1]
            if(Regex("(?i)\\b(all|every|tabs?|tasks?|and|then|messages?|chats?|account)\\b").containsMatchIn(name))return null
            return candidate(VoiceAction.Navigate.HOME)
        }
        match("(?:go back|come back|return|take me back|switch back|bring me back|go|take me) to (?:the )?(?:jarvis|baloch jarvis|baloch assistant|assistant)(?: app)?")?.let{return candidate(VoiceAction.Navigate.ASSISTANT)}
        match("(?:take me|return|go|bring me)(?: back)? (?:to )?(?:the )?home(?: screen)?")?.let{return candidate(VoiceAction.Navigate.HOME)}
        match("(?:go|take me|come) back(?: one (?:screen|page))?")?.let{return candidate(VoiceAction.Navigate.BACK)}
        match("(?:show|switch to|open) (?:the )?(?:app switcher|recent apps|recents)")?.let{return candidate(VoiceAction.Navigate.RECENTS)}
        match("(?:scroll|swipe|move|go) (?:a little |a bit |further )?(up|down|left|right)(?: (?:again|a bit|a little|a bit more|one more time|further))?")?.let{return candidate(VoiceAction.Scroll.valueOf(it[1].uppercase(Locale.ROOT)))}
        match("(?:scroll|swipe) (up|down|left|right) (twice|two times|2 times|three times|3 times|four times|4 times)")?.let{
            val count=when(it[2].lowercase(Locale.ROOT)){"twice","two times","2 times"->2;"three times","3 times"->3;else->4}
            val direction=VoiceAction.Scroll.valueOf(it[1].uppercase(Locale.ROOT))
            return VoicePlan(List(count){direction})
        }
        match("(?:tap|click|press|select|choose|activate) (?:on )?(?:the )?(.+?)")?.let{
            if(hasSearchableApp)return candidate(VoiceAction.Select(it[1].trim()))
        }
        // Existing direct command routes handle exact opens/phone actions; new synonyms preserve app names.
        match("(?:switch(?: over)? to|go to|bring up|take me to) (.+)")?.let{return candidate(VoiceAction.Open(appName(it[1])))}
        if(hasSearchableApp)match("$search (.+)")?.let{return query(null,it[1])}
        return null
    }
}

object VoicePlanPolicy {
    private val actionWords=Regex("(?i)\\b(?:and then|then|and (?:open|launch|send|call|dial|delete|remove|tap|click|press|type|buy|pay|transfer|search|find|install|uninstall|close|exit|unlock|enable|disable))\\b")
    private val blockedRequest=Regex("(?i)\\b(?:password|passcode|otp|verification code|api key|private key|recovery phrase|credit card|payment|bank transfer|factory reset|unlock|bypass|uninstall|delete|erase|send (?:a |the )?(?:message|text|email)|make (?:a |the )?call)\\b")
    fun eligibleForCloud(raw:String)=raw.length in 1..1000 && !raw.any{it.isISOControl()} && !blockedRequest.containsMatchIn(raw) && !SystemCommands.protectedDictation(raw)
    fun validName(s:String)=s.length in 1..90 && s==s.trim() && s.any{it.isLetterOrDigit()} && s.all{it.isLetterOrDigit()||it in " ._&+-'’"} && !actionWords.containsMatchIn(s) && !SystemCommands.protectedLabel(s)
    fun validQuery(s:String)=s.length in 1..300 && s==s.trim() && s.any{it.isLetterOrDigit()} && !s.any{it.isISOControl()} && !actionWords.containsMatchIn(s) && !SystemCommands.protectedDictation(s)
    // Label selection is limited to explicit navigation controls and requires confirmation. Do not
    // allow action labels that post, purchase, send, delete, grant permissions or change accounts.
    private val blockedControl=Regex("(?i)\\b(?:send|post|publish|share|buy|pay|transfer|delete|remove|erase|install|uninstall|allow|accept|agree|confirm|submit|sign out|log out|block|report|call|subscribe|purchase|order|checkout|password|pin|otp|permission|private|account)\\b")
    fun validControl(s:String)=s.length in 1..80&&s==s.trim()&&s.any{it.isLetterOrDigit()}&&!s.any{it.isISOControl()}&&!actionWords.containsMatchIn(s)&&!blockedControl.containsMatchIn(s)&&!SystemCommands.protectedLabel(s)
    fun valid(p:VoicePlan):Boolean {
        if(p.actions.size !in 1..4)return false
        // Foreground context is verified for every chained app operation. Global navigation invalidates it.
        var scoped=true
        for(action in p.actions){
            when(action){
                is VoiceAction.Open->{if(!validName(action.app))return false;scoped=true}
                is VoiceAction.Search->{
                    if(!validQuery(action.query)||(action.app!=null&&!validName(action.app))||(action.app==null&&!scoped))return false
                    scoped=action.app==null||NaturalVoice.webEngine(action.app)==null
                }
                is VoiceAction.OpenSearch->{if(action.app?.let{!validName(it)}?:!scoped)return false;scoped=true}
                is VoiceAction.Scroll->if(!scoped)return false
                is VoiceAction.Select->if(!scoped||!validControl(action.label))return false
                is VoiceAction.Navigate->scoped=false
            }
        }
        return true
    }
    fun directLocal(p:VoicePlan)=valid(p)&&p.actions.all{it is VoiceAction.Open||it is VoiceAction.Scroll||it is VoiceAction.Search||it is VoiceAction.OpenSearch}
    /** No fabricated app/search strings, no private screen data, no arbitrary tools. */
    fun cloudValid(p:VoicePlan,utterance:String):Boolean {
        if(!valid(p)||!eligibleForCloud(utterance))return false
        fun normalized(s:String)=s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()
        val text=" ${normalized(utterance)} "
        fun grounded(s:String):Boolean=normalized(s).let{it.isNotBlank()&&text.contains(" $it ")}
        return p.actions.all{when(it){
            is VoiceAction.Open->grounded(it.app)
            is VoiceAction.Search->(it.app==null||grounded(it.app))&&grounded(it.query)
            is VoiceAction.OpenSearch->it.app==null||grounded(it.app)
            is VoiceAction.Select->grounded(it.label)
            else->true
        }}
    }
}
