package com.balochcoder.assistant.platform

import com.balochcoder.assistant.domain.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay

/** Structured, bounded, fail-fast, scope-checked. No shell, arbitrary intents or permission changes. */
object DynamicVoiceExecutor {
    suspend fun run(access:JarvisAccessibilityService,plan:VoicePlan,boundPackage:String?,allowed:()->Boolean={true}):String {
        if(!VoicePlanPolicy.valid(plan))return "Invalid voice plan. Nothing ran."
        val report=mutableListOf<String>()
        var expected=boundPackage?:access.activePackage()
        fun fail(message:String)=PhoneTools.Result(message,success=false)
        fun contextual(action:VoiceAction?)=action is VoiceAction.Scroll||action is VoiceAction.Select||(action is VoiceAction.Search&&action.app==null)||(action is VoiceAction.OpenSearch&&action.app==null)
        for((i,action) in plan.actions.withIndex()){
            currentCoroutineContext().ensureActive()
            if(JarvisAccessibilityService.current()!==access||!access.unlocked()||!allowed())return (report+"Voice action stopped.").joinToString(" ")
            if(contextual(action)&&(expected==null||access.activePackage()!=expected))return (report+"The active app changed. Repeat your command.").joinToString(" ")
            val next=plan.actions.getOrNull(i+1)
            val result=when(action){
                is VoiceAction.Open->{
                    val pkg=PhoneTools.resolveAppPackage(access,action.app)
                    if(contextual(next)){
                        if(pkg==null)fail("I couldn't identify the exact installed app for the next action.")
                        else if(!PhoneTools.launchPackage(access,pkg))fail("I couldn't open ${action.app}.")
                        else if(!access.awaitApp(pkg,allowed))fail("${action.app} did not become the active app. Stopped.")
                        else {expected=pkg;PhoneTools.Result("Opened ${action.app}.",true)}
                    }else{
                        expected=pkg
                        access.device(DeviceCommand.Open(action.app))
                    }
                }
                is VoiceAction.Search->{
                    val engine=NaturalVoice.webEngine(action.app)
                    if(engine!=null){expected=null;access.device(DeviceCommand.Search(engine,action.query))}
                    else{
                        if(action.app!=null)expected=PhoneTools.resolveAppPackage(access,action.app)
                        access.searchApp(action.app,action.query,expected,allowed)
                    }
                }
                is VoiceAction.OpenSearch->{
                    if(action.app!=null)expected=PhoneTools.resolveAppPackage(access,action.app)
                    access.searchApp(action.app,null,expected,allowed)
                }
                is VoiceAction.Select->{
                    val message=access.selectControl(action.label,expected)
                    PhoneTools.Result(message,success=message=="Control activated.")
                }
                is VoiceAction.Navigate->{
                    expected=null
                    val message=when(action){
                        VoiceAction.Navigate.HOME->access.home()
                        VoiceAction.Navigate.BACK->access.back()
                        VoiceAction.Navigate.ASSISTANT->access.assistant()
                        VoiceAction.Navigate.RECENTS->access.recents()
                    }
                    PhoneTools.Result(message,success=message.startsWith("Opened")||message.startsWith("Went back")||message.startsWith("Opening Baloch"))
                }
                is VoiceAction.Scroll->access.scroll(SystemCommand.Direction.valueOf(action.name),expected).let{PhoneTools.Result(it,success=it=="Scrolled."||it=="Scroll gesture completed.")}
            }
            report+=result.message
            if(!result.success)return (report+if(plan.actions.size>1)"Stopped at step ${i+1} of ${plan.actions.size}." else "").joinToString(" ").trim()
            if(i<plan.actions.lastIndex)delay(350)
        }
        return report.joinToString(" ")
    }
}
