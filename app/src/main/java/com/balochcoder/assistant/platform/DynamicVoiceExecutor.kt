package com.balochcoder.assistant.platform

import com.balochcoder.assistant.domain.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay

/** Sequential, bounded, fail-fast. No implicit click/send, shell, intents from AI or permission changes. */
object DynamicVoiceExecutor {
    suspend fun run(access:JarvisAccessibilityService,plan:VoicePlan,boundPackage:String?,allowed:()->Boolean={true}):String {
        if(!VoicePlanPolicy.valid(plan))return "Invalid voice plan. Nothing ran."
        val report=mutableListOf<String>()
        for((i,action) in plan.actions.withIndex()){
            currentCoroutineContext().ensureActive()
            if(JarvisAccessibilityService.current()!==access||!access.unlocked()||!allowed())return (report+"Voice action stopped.").joinToString(" ")
            val result=when(action){
                is VoiceAction.Open->access.device(DeviceCommand.Open(action.app))
                is VoiceAction.Search->{
                    val engine=NaturalVoice.webEngine(action.app)
                    if(engine!=null)access.device(DeviceCommand.Search(engine,action.query))
                    else access.searchApp(action.app,action.query,boundPackage)
                }
                is VoiceAction.Navigate->{
                    val message=when(action){
                        VoiceAction.Navigate.HOME->access.home()
                        VoiceAction.Navigate.BACK->access.back()
                        VoiceAction.Navigate.ASSISTANT->access.assistant()
                        VoiceAction.Navigate.RECENTS->access.recents()
                    }
                    PhoneTools.Result(message,success=message.startsWith("Opened")||message.startsWith("Went back")||message.startsWith("Opening Baloch"))
                }
                is VoiceAction.Scroll->access.scroll(SystemCommand.Direction.valueOf(action.name)).let{PhoneTools.Result(it,success=it=="Scrolled.")}
            }
            report+=result.message
            if(!result.success)return (report+if(plan.actions.size>1)"Stopped at step ${i+1} of ${plan.actions.size}." else "").joinToString(" ").trim()
            // Give Android a short window to settle before the next explicit step.
            if(i<plan.actions.lastIndex)delay(500)
        }
        return report.joinToString(" ")
    }
}
