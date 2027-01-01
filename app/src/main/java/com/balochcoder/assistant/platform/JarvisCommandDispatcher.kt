package com.balochcoder.assistant.platform

import android.content.Context
import android.os.SystemClock
import com.balochcoder.assistant.domain.*
import com.balochcoder.assistant.data.Store
import com.balochcoder.assistant.data.RoutineStore
import com.balochcoder.assistant.data.AssistantPreferences
import com.balochcoder.assistant.data.GitHubClient
import com.balochcoder.assistant.data.GeminiVoicePlanner
import com.balochcoder.assistant.data.GeminiCredentialStore
import com.balochcoder.assistant.data.CloudErrors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Local-first routing + explicitly approved, validated cloud plans. The model never invokes Android APIs. */
class JarvisCommandDispatcher(private val context:Context){
    private val gate=ConfirmationGate()
    private val preferences=AssistantPreferences(context)
    private val cloudPlanner=GeminiVoicePlanner()
    private data class PendingVoice(val plan:VoicePlan,val at:Long,val scope:String,val pkg:String?,val cloud:Boolean)
    private var pendingVoice:PendingVoice?=null
    private fun cloudAllowed()=preferences.cloudEnabled&&preferences.voiceCloudEnabled
    private var pendingPlan:Pair<Plan,Long>?=null
    private var pendingRoutine:Pair<RoutinePlan,Long>?=null
    private var screen:ScreenSnapshot?=null
    private var pendingScreen:Pair<ScreenSnapshot,Int>?=null
    private val routines=RoutineExecutor(context)
    data class Result(val spoken:String,val end:Boolean=false,val changedData:Boolean=false,val confirmationPending:Boolean=false)
    fun clear(){pendingVoice=null;gate.clear();pendingPlan=null;pendingRoutine=null;screen=null;pendingScreen=null}
    suspend fun dispatch(raw:String):Result{
        val text=raw.trim().take(1000)
        val parsed=SystemCommands.parse(text)
        if(parsed==SystemCommand.Stop){clear();return Result("Voice control ended.",true)}
        val access=JarvisAccessibilityService.current()?:return Result("Voice navigation service is disconnected.",true)
        if(!access.unlocked())return Result("Phone locked. Voice session ended.",true)
        val now=SystemClock.elapsedRealtime()
        pendingPlan=pendingPlan?.takeIf{now-it.second in 0..20_000}
        pendingRoutine=pendingRoutine?.takeIf{now-it.second in 0..60_000}
        pendingScreen=pendingScreen?.takeIf{now-it.first.at in 0..60_000}
        pendingVoice=pendingVoice?.takeIf{now-it.at in 0..45_000&&(!it.cloud||cloudAllowed())}
        val pending=gate.peek(now)
        if(pending!=null||pendingPlan!=null||pendingRoutine!=null||pendingScreen!=null||pendingVoice!=null){
            if(SystemCommands.cancellation(text)){clear();return Result("Cancelled.")}
            if(SystemCommands.confirmation(text)){
                val plan=pendingPlan?.first
                val routine=pendingRoutine?.first
                val selected=pendingScreen
                val voicePlan=pendingVoice
                val command=gate.consume(now,access.windowScope());clear()
                return when{
                    voicePlan!=null->{
                        if((voicePlan.cloud&&!cloudAllowed())||!access.unlocked()||access.windowScope()!=voicePlan.scope)return Result("Voice plan expired or the screen changed. Repeat your request.")
                        Result(DynamicVoiceExecutor.run(access,voicePlan.plan,voicePlan.pkg){!voicePlan.cloud||cloudAllowed()})
                    }
                    selected!=null->{
                        val fresh=access.screenSnapshot()
                        val label=fresh?.let{selected.first.selected(selected.second,now,it)}
                        Result(if(label==null)"Screen changed or selection expired. Say read screen again." else access.tap(label))
                    }
                    routine!=null->{ val run=routines.run(routine);Result(run.summary(),changedData=run.changedData) }
                    plan!=null->save(plan)
                    command!=null->Result(execute(access,command))
                    else->Result("Confirmation expired or the screen changed. Repeat your command.")
                }
            }
            return Result("Please say confirm or cancel for the pending action.",confirmationPending=true)
        }
        if(text.trimEnd('?', '.', '!').lowercase() in setOf("read screen","show controls","what is on my screen","what's on my screen","describe screen","what can i tap","what buttons are here","show me the controls","list screen controls")){
            if(!AssistantPreferences(context).screenEnabled)return Result("Enable screen understanding in More, Settings in Jarvis first.")
            screen=access.screenSnapshot()
            val snap=screen?:return Result("Screen unavailable, protected, or too complex. Use manual controls.")
            return Result(if(snap.labels.isEmpty())"${snap.app}. No unique accessible controls found." else "${snap.app}. "+snap.labels.mapIndexed{i,label->"${i+1}: $label"}.joinToString(". ")+". Say tap option followed by its number, then confirm.")
        }
        ScreenPolicy.option(text)?.let{index->
            val snap=screen
            val current=access.screenSnapshot()
            if(snap==null||current==null||snap.selected(index,now,current)==null)return Result("Say read screen again before choosing an option.")
            pendingScreen=snap to index
            return Result("Activate ${snap.labels[index-1]}? Say confirm or cancel.",confirmationPending=true)
        }
        if(Regex("(?i)^(?:tap|choose|select) option\\b").containsMatchIn(text))return Result("Choose an option number from the most recent screen list.")
        screen=null
        if(text.equals("plan today",true)||text.equals("daily briefing",true)){
            val brief=withContext(Dispatchers.IO){Store(context).use{DailyPlanner.build(it.all())}}
            return Result(brief.summary())
        }
        if(text.equals("show calendar agenda",true)||text.equals("today's calendar",true)){
            if(!CalendarTools.permitted(context))return Result("Allow calendar access in More, Developer first.")
            val agenda=withContext(Dispatchers.IO){CalendarTools.today(context)}
            return Result(CalendarTools.summary(agenda))
        }
        if(text.startsWith("calendar event ",true)){
            val draft=CalendarDraft.parse(text)?:return Result("Say calendar event Study tomorrow at 10:00 for 30 minutes.")
            return Result(CalendarTools.draft(context,draft))
        }
        if(text.startsWith("github status ",true)){
            val repo=RepoRef.parse(text.drop(14))?:return Result("Say GitHub status owner slash repository.")
            return try{Result(GitHubClient().fetch(repo).summary())}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){Result("GitHub unavailable, rate limited, or repository private. Try More, Developer.")}
        }
        if(text.equals("list routines",true)||text.equals("show routines",true)){
            val list=withContext(Dispatchers.IO){RoutineStore(context).all()}
            return Result(list.joinToString(". "){it.name}.take(700))
        }
        val foreground=access.foregroundSearchPackage()
        // Search is safer than a generic tap: select the search affordance only, never a result/chat.
        val searchTap=(parsed is SystemCommand.Tap&&Regex("(?i)^search(?: (?:icon|box|button|bar|field))?(?: (?:in|on|inside) .+)?$").matches(parsed.label.trim()))
        if(parsed==null||searchTap){
            NaturalVoice.parse(text,foreground!=null)?.let{
                if(VoicePlanPolicy.directLocal(it)||(it.actions.size==1&&it.actions.single() !is VoiceAction.Select))return Result(DynamicVoiceExecutor.run(access,it,foreground))
                // Arbitrary explicit control labels and cloud-generated plans are still reviewed.

                val scope=access.windowScope()?:return Result("No active screen. Repeat your request.")
                pendingVoice=PendingVoice(it,now,scope,foreground,false)
                return Result("I propose: ${it.preview()}. Say confirm or cancel.",confirmationPending=true)
            }
        }
        // Read the local catalog only for routine-shaped requests, not every spoken command.
        val routineCandidate=text.startsWith("run ",true)||text.startsWith("start ",true)||text.startsWith("set timer",true)||text.startsWith("set a timer",true)||Regex("(?i)\\s+then\\s+").containsMatchIn(text)
        if(routineCandidate){
            val catalog=withContext(Dispatchers.IO){RoutineStore(context).all()}
            when(val result=RoutinePolicy.resolve(text,catalog)){
                is RoutineResolution.Ready->{
                    val plan=result.plan
                    pendingRoutine=plan to now
                    return Result("Run ${plan.name}? ${plan.commands.joinToString(". ")}. Say confirm or cancel.",confirmationPending=true)
                }
                is RoutineResolution.Invalid->{
                    if(cloudAllowed()&&!Regex("(?i)^(?:run|start) |^set (?:a )?timer").containsMatchIn(text)&&VoicePlanPolicy.eligibleForCloud(text))
                        return proposeCloud(text,access,foreground)
                    return Result(result.message)
                }
                RoutineResolution.NotRoutine->Unit
            }
        }
        if(parsed!=null){
            if(SystemCommands.requiresConfirmation(parsed)){
                if(parsed==SystemCommand.Navigation.CLOSE_ALL_TABS && access.windowScope()==null)return Result("Open your browser first.")
                val scope=if(parsed is SystemCommand.Tap||parsed is SystemCommand.Dictate||parsed==SystemCommand.Navigation.CLOSE_ALL_TABS)access.windowScope() else null
                if((parsed is SystemCommand.Tap||parsed is SystemCommand.Dictate||parsed==SystemCommand.Navigation.CLOSE_ALL_TABS)&&scope==null)return Result("No active screen.")
                gate.stage(parsed,now,scope)
                return Result(when(parsed){SystemCommand.Navigation.CLOSE_ALL_APPS->"This can discard recent app screens. Say confirm or cancel.";SystemCommand.Navigation.CLOSE_ALL_TABS->"This can discard all open browser tabs. Say confirm or cancel.";is SystemCommand.Tap->"Activate ${parsed.label}? Say confirm or cancel.";is SystemCommand.Dictate->"Enter the dictated text into this field? Say confirm or cancel.";else->"Confirm this action or say cancel."},confirmationPending=true)
            }
            return Result(execute(access,parsed))
        }
        DeviceCommands.parse(text)?.let{
            val result=access.device(it)
            if(result.success||it !is DeviceCommand.Open||!cloudAllowed())return Result(result.message)
            return proposeCloud(text,access,foreground)
        }
        val lower=text.lowercase()
        when{
            lower in setOf("show today","today","read tasks","show tasks","read my tasks")->{
                val rows=withContext(Dispatchers.IO){Store(context).use{it.recent(Kind.TASK,10,pendingOnly=true)}}
                return Result(if(rows.isEmpty())"No pending tasks." else rows.joinToString(". "){it.title})
            }
            lower in setOf("show projects","show my projects","list projects")->{
                val rows=withContext(Dispatchers.IO){Store(context).use{it.recent(Kind.PROJECT,10)}}
                return Result(if(rows.isEmpty())"No saved projects." else rows.joinToString(". "){it.title})
            }
            lower.startsWith("recall ")||lower=="show memory"->{
                val search=if(lower.startsWith("recall "))text.drop(7) else null
                val rows=withContext(Dispatchers.IO){Store(context).use{MemorySearch.rank(it.all(),search.orEmpty(),5)}}
                return Result(if(rows.isEmpty())"No matching memories." else rows.joinToString(". "){it.title+" "+it.body.take(180)})
            }
            lower in setOf("read notifications","show notifications")->{
                val rows=NotificationMonitor.groups.value
                return Result(if(!NotificationMonitor.permitted(context))"Enable notification access from the assistant Inbox." else if(rows.isEmpty())"No active notifications." else rows.take(10).joinToString(". "){"${it.app}: ${it.count} active notifications"} )
            }
        }
        val plan=OfflineAgent.plan(text)
        if(plan!=null){
            val error=PlanPolicy.validate(plan)
            if(error!=null)return Result(error)
            if(plan.tool==Tool.ANSWER)return Result(plan.title+" "+plan.body)
            if(plan.tool==Tool.OPEN)return Result("Use the exact app name.")
            pendingPlan=plan to now
            return Result("Save ${plan.tool.name.lowercase().replace('_',' ')}: ${plan.title}? Say confirm or cancel.",confirmationPending=true)
        }
        return proposeCloud(text,access,foreground)
    }
    private suspend fun proposeCloud(text:String,access:JarvisAccessibilityService,foreground:String?):Result{
        if(!VoicePlanPolicy.eligibleForCloud(text))return Result("I can't automate that request safely. Use manual controls for sensitive or destructive operations.")
        if(!cloudAllowed())return Result("I couldn't map that request yet. Try saying it another way, or enable Dynamic voice with Gemini in Jarvis Settings.")
        val scope=access.windowScope()?:return Result("No active screen. Try again.")
        val key=try{withContext(Dispatchers.IO){GeminiCredentialStore(context).read()}}
        catch(e:CancellationException){throw e}catch(_:Exception){return Result("Your saved Gemini key is unavailable. Check Settings.")}
        if(key==null)return Result("Add your Gemini API key in Settings.")
        if(!access.unlocked()||!cloudAllowed()||access.windowScope()!=scope)return Result("Voice request stopped.")
        val proposal=try{cloudPlanner.propose(text,key,preferences.model)}
        catch(e:CancellationException){throw e}catch(e:Exception){return Result("Dynamic voice planning failed. "+CloudErrors.message(e))}
        if(!cloudAllowed()||JarvisAccessibilityService.current()!==access||!access.unlocked()||access.windowScope()!=scope)return Result("The screen or voice settings changed. Repeat your request.")
        if(proposal==null)return Result("I couldn't make a safe action plan for that request. Try naming the app and what to search for, or say read screen.")
        pendingVoice=PendingVoice(proposal,SystemClock.elapsedRealtime(),scope,foreground,true)
        return Result("I propose: ${proposal.preview()}. Say confirm or cancel.",confirmationPending=true)
    }
    private suspend fun save(plan:Plan):Result{
        val error=PlanPolicy.validate(plan)
        if(error!=null)return Result(error)
        val kind=Kind.valueOf(plan.tool.name)
        val entry=Entry(0,kind,plan.title,plan.body,plan.project,plan.due)
        val id=withContext(Dispatchers.IO){Store(context).use{it.add(entry)}}
        if(kind==Kind.REMINDER)Reminders(context).schedule(entry.copy(id=id))
        return Result("Saved ${plan.title}.",changedData=true)
    }
    private suspend fun execute(access:JarvisAccessibilityService,c:SystemCommand):String=when(c){
        SystemCommand.Navigation.BACK->access.back()
        SystemCommand.Navigation.HOME->access.home()
        SystemCommand.Navigation.RECENTS->access.recents()
        SystemCommand.Navigation.NOTIFICATIONS->access.notifications()
        SystemCommand.Navigation.QUICK_SETTINGS->access.quickSettings()
        SystemCommand.Navigation.ASSISTANT->access.assistant()
        SystemCommand.Navigation.CLOSE_ALL_APPS->access.closeAllApps()
        SystemCommand.Navigation.CLOSE_ALL_TABS->access.closeAllTabs()
        is SystemCommand.Direction->access.scroll(c)
        is SystemCommand.Tap->access.tap(c.label)
        is SystemCommand.Dictate->access.dictate(c.text)
        SystemCommand.Help->"Say open Facebook and scroll down, tap search in WhatsApp, find Asim in WhatsApp, switch to YouTube, search Google for coding, go back, go home, open recent apps, close all apps, scroll down, tap a visible label, type text, show today, remember, or stop listening. Say read screen and tap option, plan today, show calendar agenda, list routines or run learning session. For protected screens, use manual controls."
        SystemCommand.Stop->"Voice session ended."
    }
}
