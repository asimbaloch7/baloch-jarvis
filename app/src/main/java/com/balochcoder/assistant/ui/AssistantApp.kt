package com.balochcoder.assistant.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import java.time.format.TextStyle as DayTextStyle
import java.util.Locale
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.balochcoder.assistant.data.CredentialState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.balochcoder.assistant.R
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.domain.*
import com.balochcoder.assistant.platform.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun AssistantApp(vm:AgentViewModel=viewModel(),voiceRequest:Int=0){
    val revision by JarvisVoiceService.dataRevision.collectAsState()
    LaunchedEffect(revision){if(revision>0)vm.reload()}
    MaterialTheme(colorScheme=Palette,typography=JarvisTypography,shapes=JarvisShapes) {
        var tab by rememberSaveable{mutableStateOf(if(voiceRequest>0)Tab.AGENT else Tab.TODAY)}
        var consumedVoiceRequest by rememberSaveable{mutableIntStateOf(0)}
    LaunchedEffect(voiceRequest){if(voiceRequest>0)tab=Tab.AGENT}
        val keyboardVisible=WindowInsets.ime.getBottom(LocalDensity.current)>0
        var more by rememberSaveable{mutableStateOf(MoreTab.INBOX)}
        var editKind by remember{mutableStateOf<Kind?>(null)}
        var preProject by remember{mutableStateOf("")}
        var deleting by remember{mutableStateOf<Entry?>(null)}
        val context=LocalContext.current
        val snack=remember{SnackbarHostState()}
        val notifications by vm.notificationGroups.collectAsState()
        val permissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ }
        fun askNotifications(){if(Build.VERSION.SDK_INT>=33)permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)}
        LaunchedEffect(vm.status){ if(vm.status.isNotEmpty()){snack.showSnackbar(vm.status);vm.clearStatus()} }
        Scaffold(
            containerColor=Paper,
            modifier=Modifier.fillMaxSize(),
            contentWindowInsets=WindowInsets.safeDrawing,
            topBar={if(!keyboardVisible)AppHeader(vm.hasApiKey){tab=Tab.MORE;more=MoreTab.SETTINGS}},
            bottomBar={if(!keyboardVisible)OrbitDock(tab){tab=it}},
            snackbarHost={SnackbarHost(snack)}
        ){pad->
            Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()){
                when(tab){
                    Tab.TODAY -> Today(vm,{kind->preProject="";editKind=kind},{tab=Tab.AGENT}, {deleting=it},::askNotifications)
                    Tab.AGENT -> Agent(vm,if(voiceRequest!=consumedVoiceRequest)voiceRequest else 0,keyboardVisible,{consumedVoiceRequest=voiceRequest})
                    Tab.PROJECTS -> Projects(vm,{editKind=Kind.PROJECT;preProject=""},{p->preProject=p;editKind=Kind.TASK},{deleting=it})
                    Tab.MEMORY -> Memory(vm,{editKind=Kind.MEMORY;preProject=""},{deleting=it})
                    Tab.MORE -> Column{
                        ToolRail(more){more=it}
                        when(more){
                            MoreTab.INBOX -> Inbox(notifications)
                            MoreTab.DRAFTS -> DraftsScreen(vm,{k->editKind=k;preProject=""},{deleting=it})
                            MoreTab.ROUTINES -> RoutinesScreen(vm)
                            MoreTab.DEVELOPER -> DeveloperScreen(vm)
                            MoreTab.SETTINGS -> SettingsScreen(vm,::askNotifications)
                        }
                    }
                }
            }
        }
        editKind?.let { kind -> EntryDialog(kind,preProject,vm.entries.filter{it.kind==Kind.PROJECT}.map{it.title},{editKind=null},
            {title,body,project,due->vm.save(kind,title,body,project,due);editKind=null;if(kind==Kind.REMINDER)askNotifications()}) }
        deleting?.let{entry->AlertDialog(onDismissRequest={deleting=null},title={Text("Delete this item?")},text={Text(entry.title)},
            confirmButton={TextButton(onClick={vm.delete(entry);deleting=null}){Text("Delete")}},dismissButton={TextButton(onClick={deleting=null}){Text("Keep")}})}
        vm.routineProposal?.let{plan->
            AlertDialog(onDismissRequest={vm.cancelRoutine()},title={Text("Run ${plan.name}?")},
                text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    plan.commands.forEachIndexed{index,command->Text("${index+1}. $command")}
                    Text("Jarvis runs these steps in order and stops on a failure. Earlier completed actions are not undone.",fontSize=13.sp,color=Muted)
                }},confirmButton={Button(onClick={vm.approveRoutine()}){Text("Run routine")}},
                dismissButton={TextButton(onClick={vm.cancelRoutine()}){Text("Cancel")}})
        }
        vm.proposal?.let{p->
            AlertDialog(onDismissRequest={vm.cancelProposal()},title={Text("Review action")},
                text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(p.tool.name.replace('_',' '),color=Orange,fontWeight=FontWeight.Bold,fontSize=12.sp)
                    Text(p.title,fontWeight=FontWeight.Bold)
                    if(p.body.isNotBlank())Text(p.body)
                    if(p.project.isNotBlank())Text("Project: ${p.project}")
                    p.due?.let{Text(Dates.label(it))}
                    Text(if(p.tool==Tool.OPEN)"This opens an app or supported settings screen. It will not bypass the lock screen." else "This action will be saved locally. Drafts are never sent automatically. In voice mode, say approve or cancel.",fontSize=13.sp,color=Muted)
                }},confirmButton={Button(onClick={vm.acceptProposal(context);if(p.tool==Tool.REMINDER)askNotifications()}){Text("Approve")}},
                dismissButton={TextButton(onClick={vm.cancelProposal()}){Text("Cancel")}})
        }
    }
}

@Composable private fun SectionTitle(title:String,subtitle:String?=null){
    Column(Modifier.padding(bottom=2.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(title,style=MaterialTheme.typography.headlineLarge,color=Ink)
        if(subtitle!=null)Text(subtitle,color=Muted,style=MaterialTheme.typography.bodyMedium)
    }
}
@Composable private fun Panel(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    Surface(modifier=modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),color=Panel,border=BorderStroke(1.dp,Outline)){
        Column(Modifier.padding(17.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable private fun PanelHeading(title:String,icon:Int,accent:Color=Orange,subtitle:String?=null){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        IconTile(icon,accent)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium)
            if(subtitle!=null)Text(subtitle,style=MaterialTheme.typography.bodySmall,color=Muted)
        }
    }
}
@Composable private fun Empty(text:String,icon:Int=R.drawable.ui_note,accent:Color=Lilac){
    Panel{
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            IconTile(icon,accent,44.dp)
            Text(text,color=Muted,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.weight(1f))
        }
    }
}
@Composable private fun QuickAction(title:String,icon:Int,accent:Color,onClick:()->Unit,modifier:Modifier=Modifier){
    Surface(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(18.dp),color=Panel,border=BorderStroke(1.dp,Outline)){
        Row(Modifier.padding(horizontal=12.dp,vertical=12.dp).heightIn(min=38.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)){
            IconTile(icon,accent,34.dp)
            Text(title,style=MaterialTheme.typography.labelLarge,modifier=Modifier.weight(1f))
        }
    }
}
@Composable private fun EntryCard(entry:Entry,onDone:((Boolean)->Unit)?=null,onDelete:()->Unit,onShare:(()->Unit)?=null,children:(@Composable ()->Unit)?=null){
    val accent=kindAccent(entry.kind)
    Panel {
        Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(11.dp)){
            IconTile(kindIcon(entry.kind),accent)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(entry.title,style=MaterialTheme.typography.titleMedium,color=if(entry.done)Muted else Ink)
                if(entry.project.isNotBlank())Text(entry.project,color=Lilac,style=MaterialTheme.typography.labelMedium)
                if(entry.body.isNotBlank()&&entry.body!=entry.title)Text(entry.body,color=Muted,style=MaterialTheme.typography.bodyMedium)
                entry.due?.let{
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        val dueTint=if(it<System.currentTimeMillis()&&!entry.done)Coral else accent
                        Glyph(R.drawable.ui_clock,tint=dueTint,size=14.dp)
                        Text(Dates.label(it)+(if(it<System.currentTimeMillis()&&!entry.done)" · overdue" else ""),color=dueTint,style=MaterialTheme.typography.labelMedium)
                    }
                }
                if(entry.done)Text("Completed",color=Mint,style=MaterialTheme.typography.labelMedium)
            }
            if(onDone!=null)Checkbox(checked=entry.done,onCheckedChange=onDone,modifier=Modifier.padding(top=0.dp))
        }
        children?.invoke()
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
            if(onShare!=null)TextButton(onClick=onShare){Glyph(R.drawable.ui_share,tint=Orange,size=18.dp);Spacer(Modifier.width(7.dp));Text("Share draft")}
            IconButton(onClick=onDelete){Glyph(R.drawable.ui_delete,"Delete ${entry.title}",Muted,20.dp)}
        }
    }
}
@Composable private fun StorageNotice(vm:AgentViewModel){
    Panel{
        Text(if(vm.storageUnavailable)"Saved data is unavailable. Jarvis will not reset it." else "Opening encrypted planner…",color=if(vm.storageUnavailable)Coral else Muted)
        if(vm.storageUnavailable)OutlinedButton(onClick=vm::reload){Text("Retry")}
    }
}
@Composable private fun DayHero(pending:Int,completed:Int,onAgent:()->Unit){
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=Cream,contentColor=DarkInk){
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f)){
                    Text("Focus overview",style=MaterialTheme.typography.headlineMedium,color=DarkInk)
                    Text("Tasks and reminders",style=MaterialTheme.typography.bodySmall,color=Color(0xFF695140))
                }
                OrbitMark(59.dp,true)
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)){
                Column(Modifier.weight(1f)){
                    Text(pending.toString(),fontWeight=FontWeight.Black,fontSize=39.sp,lineHeight=41.sp,color=DarkInk)
                    Text("Open items",color=Color(0xFF695140),style=MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.height(48.dp).width(1.dp).background(Color(0xFFCBAE88)))
                Column(Modifier.weight(1f)){
                    Text(completed.toString(),fontWeight=FontWeight.Black,fontSize=39.sp,lineHeight=41.sp,color=DarkInk)
                    Text("Completed",color=Color(0xFF695140),style=MaterialTheme.typography.bodySmall)
                }
            }
            val total=pending+completed
            if(total>0){
                LinearProgressIndicator(progress={completed.toFloat()/total},modifier=Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),color=DarkInk,trackColor=Color(0xFFDEC09A))
            }
            Button(onClick=onAgent,colors=ButtonDefaults.buttonColors(containerColor=DarkInk,contentColor=Cream),
                modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){
                Text("Ask Jarvis");Spacer(Modifier.width(10.dp));Glyph(R.drawable.ui_arrow,tint=Cream,size=18.dp)
            }
        }
    }
}
@Composable private fun WeekCard(entries:List<Entry>){
    val today=LocalDate.now()
    var selectedEpoch by rememberSaveable{mutableLongStateOf(today.toEpochDay())}
    val selected=LocalDate.ofEpochDay(selectedEpoch)
    val start=WeekAgenda.startOfWeek(selected)
    val days=remember(entries,start){WeekAgenda.days(entries,start)}
    val selectedItems=days.firstOrNull{it.date==selected}?.items.orEmpty()
    val monthFormat=DateTimeFormatter.ofPattern("MMM yyyy")
    val end=start.plusDays(6)
    val title=when{start.month==end.month->start.format(monthFormat);start.year==end.year->start.format(DateTimeFormatter.ofPattern("MMM"))+" – "+end.format(monthFormat);else->start.format(monthFormat)+" – "+end.format(monthFormat)}
    Panel{
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)){
            Column(Modifier.weight(1f)){
                Text("Week at a glance",style=MaterialTheme.typography.titleMedium)
                Text(title,color=Muted,style=MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick={selectedEpoch=selected.minusWeeks(1).toEpochDay()},modifier=Modifier.size(48.dp)){Glyph(R.drawable.ui_left,"Previous week",Muted)}
            IconButton(onClick={selectedEpoch=selected.plusWeeks(1).toEpochDay()},modifier=Modifier.size(48.dp)){Glyph(R.drawable.ui_right,"Next week",Muted)}
        }
        Row(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
            days.forEach{day->
                val active=day.date==selected
                val isToday=day.date==today
                Column(Modifier.weight(1f).heightIn(min=66.dp).clip(RoundedCornerShape(13.dp))
                    .background(if(active)Orange else if(isToday)Color(0xFF3B3027) else Elevated)
                    .selectable(selected=active,role=Role.Tab,onClick={selectedEpoch=day.date.toEpochDay()})
                    .semantics{contentDescription=day.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))+", "+day.openCount+" open items"}
                    .padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(day.date.dayOfWeek.getDisplayName(DayTextStyle.SHORT,Locale.getDefault()).take(3),
                        color=if(active)DarkInk else Muted,fontSize=10.sp,maxLines=1)
                    Text(day.date.dayOfMonth.toString(),color=if(active)DarkInk else Ink,fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if(day.openCount>0){if(active)DarkInk else Orange}else if(day.items.isNotEmpty()){if(active)DarkInk else Mint}else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color=Outline)
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(if(selected==today)"Today's deadlines" else selected.format(DateTimeFormatter.ofPattern("EEE, d MMM")),style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
            if(selected!=today)TextButton(onClick={selectedEpoch=today.toEpochDay()}){Text("Today")}
        }
        if(selectedItems.isEmpty())Text("No saved deadlines on this day.",color=Muted,style=MaterialTheme.typography.bodySmall)
        selectedItems.take(3).forEach{item->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Box(Modifier.size(7.dp).clip(CircleShape).background(if(item.done)Mint else kindAccent(item.kind)))
                Text(item.title,modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(item.due?.let{Dates.label(it).substringAfter(", ")}.orEmpty(),color=Muted,style=MaterialTheme.typography.labelMedium)
            }
        }
        if(selectedItems.size>3)Text("+ ${selectedItems.size-3} more saved items",color=Muted,style=MaterialTheme.typography.bodySmall)
    }
}
@Composable private fun Today(vm:AgentViewModel,add:(Kind)->Unit,agent:()->Unit,delete:(Entry)->Unit,permissions:()->Unit) {
    val ctxForPlannerPlaceholder=LocalContext.current
    val calendarPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)vm.refreshAgenda()}
    val focusPlan=remember(vm.agenda,vm.agendaLoaded){if(vm.agendaLoaded&&vm.agenda.size<30)FocusPlanner.plan(ZonedDateTime.now(),vm.agenda.map{BusyInterval(it.start,it.end)})else null}
    val pending=vm.entries.filter{!it.done && it.kind in setOf(Kind.TASK,Kind.REMINDER)}
    val completed=vm.entries.count{it.done&&it.kind in setOf(Kind.TASK,Kind.REMINDER)}
    val reminders=pending.filter{it.kind==Kind.REMINDER}.sortedBy{it.due}
    val tasks=vm.entries.filter{it.kind==Kind.TASK}
    val brief=remember(vm.entries){DailyPlanner.build(vm.entries)}
    val date=LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Today",date)}
        if(!vm.storageReady)item{StorageNotice(vm)}
        item{DayHero(pending.size,completed,agent)}
        item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            QuickAction("New task",R.drawable.ui_add,Orange,{add(Kind.TASK)},Modifier.weight(1f))
            QuickAction("Reminder",R.drawable.ui_bell,Sky,{add(Kind.REMINDER)},Modifier.weight(1f))
        }}
        item{WeekCard(vm.entries)}
        item{Panel{
            PanelHeading("Daily plan",R.drawable.nav_today,Orange)
            Text("${brief.overdue} overdue · ${brief.dueToday} due today · ${brief.unscheduled} unscheduled",color=Mint,fontSize=13.sp)
            if(brief.priorities.isEmpty())Text("No priorities due today.",color=Muted)
            brief.priorities.forEachIndexed{i,e->Text("${i+1}. ${e.title}"+(e.due?.let{" · "+Dates.label(it)}?:""),fontSize=14.sp)}
            HorizontalDivider()
            Text("Recommended learning time",fontWeight=FontWeight.Medium)
            Text("Web development 3h 30m  ·  Python DSA 1h 30m",color=Muted,fontSize=13.sp)
            OutlinedButton(onClick={if(CalendarTools.permitted(ctxForPlannerPlaceholder))vm.refreshAgenda() else calendarPermission.launch(Manifest.permission.READ_CALENDAR)},enabled=!vm.agendaBusy){Text("Plan around calendar")}
            if(vm.agendaBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(focusPlan!=null&&CalendarTools.permitted(ctxForPlannerPlaceholder)){
                focusPlan.blocks.forEach{b->Text("${Dates.label(b.start).substringAfter(", ")} – ${Dates.label(b.end).substringAfter(", ")}  ${b.subject}",fontSize=13.sp)}
                if(focusPlan.remainingMinutes>0)Text("${focusPlan.remainingMinutes} min cannot fit in today's available study windows.",fontSize=12.sp,color=Orange)
                Text("Suggested blocks only. Review and add events in Calendar if desired.",fontSize=12.sp,color=Muted)
            }else if(vm.agendaLoaded&&vm.agenda.size>=30)Text("Too many calendar events to safely suggest a schedule from the bounded agenda. Review Calendar manually.",color=Orange,fontSize=12.sp) else if(vm.agendaStatus.isNotBlank())Text(vm.agendaStatus,color=Muted,fontSize=12.sp)
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("Daily briefing",Modifier.weight(1f))
                Switch(checked=vm.briefingEnabled,onCheckedChange={enabled->vm.setBriefing(enabled);if(enabled)permissions()})
            }
            TextButton(onClick={
                TimePickerDialog(ctxForPlannerPlaceholder,{_,hour,minute->vm.setBriefing(vm.briefingEnabled,hour*60+minute)},vm.briefingMinutes/60,vm.briefingMinutes%60,true).show()
            }){Text("Briefing time: %02d:%02d".format(vm.briefingMinutes/60,vm.briefingMinutes%60))}
            Text("Daily alert is approximate; only counts appear in the notification.",fontSize=12.sp,color=Muted)
        }}
        item{Row(verticalAlignment=Alignment.CenterVertically){Text("Upcoming reminders",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));TextButton(onClick=permissions){Text("Enable alerts")}}}
        if(reminders.isEmpty())item{Empty("No upcoming reminders. Create one to stay on track.")}
        items(reminders,key={it.id}){e->EntryCard(e,{vm.complete(e,it)},{delete(e)})}
        item{Text("Tasks",fontSize=20.sp,fontWeight=FontWeight.Bold)}
        if(tasks.isEmpty())item{Empty("Your tasks will appear here.")}
        items(tasks.sortedBy{it.done},key={it.id}){e->EntryCard(e,{vm.complete(e,it)},{delete(e)})}
    }
}
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable private fun Agent(vm:AgentViewModel,voiceRequest:Int,keyboardVisible:Boolean,consumeVoiceRequest:()->Unit) {
    var input by rememberSaveable{mutableStateOf("")}
    var voiceConsent by remember{mutableStateOf(false)}
    var requestedWakePhrase by remember{mutableStateOf(false)}
    var voiceCloud by remember{mutableStateOf(false)}
    var micMessage by remember{mutableStateOf("")}
    val ctx=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val voice=remember{VoiceSession(ctx)}
    val systemStatus by JarvisVoiceService.status.collectAsState()
    val accessibilityConnected by JarvisAccessibilityService.connected.collectAsState()
    val globalPermissions=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){_ ->
        micMessage=JarvisVoiceService.start(ctx,requestedWakePhrase).orEmpty()
    }
    fun requestSystemVoice(wakePhrase:Boolean=false){
        requestedWakePhrase=wakePhrase;voiceConsent=false;focus.clearFocus();keyboard?.hide()
        if(voice.active){voice.stop();vm.cancelCloud()}
        if(!accessibilityConnected){
            micMessage="Enable Baloch Jarvis voice navigation in Android Accessibility, then return and start voice."
            runCatching{ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}
            return
        }
        val needs=mutableListOf<String>()
        if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)needs.add(Manifest.permission.RECORD_AUDIO)
        if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)needs.add(Manifest.permission.POST_NOTIFICATIONS)
        if(needs.isNotEmpty())globalPermissions.launch(needs.toTypedArray()) else micMessage=JarvisVoiceService.start(ctx,requestedWakePhrase).orEmpty()
    }
    // Stop the microphone whenever this screen is left or the activity is backgrounded.
    DisposableEffect(owner,voice){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE){
            if(voice.active){voice.stop("Voice paused when you left the app.");vm.cancelCloud()}
            vm.expirePendingAction()
        }}
        owner.lifecycle.addObserver(observer)
        onDispose{owner.lifecycle.removeObserver(observer);if(voice.active)vm.cancelCloud();voice.close()}
    }
    val systemSpeech=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        if(result.resultCode==Activity.RESULT_OK){
            val spoken=result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if(spoken.isNotBlank())vm.submit(spoken,voiceCloud,ctx)
        }
    }
    fun fallbackVoice(cloud:Boolean){
        voiceCloud=cloud;focus.clearFocus();keyboard?.hide()
        micMessage="Using system speech input for one automatic command."
        runCatching{systemSpeech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak a command"))}
            .onFailure{micMessage="No compatible speech service is available."}
    }
    fun beginVoice(cloud:Boolean){
        if(systemStatus.active){micMessage="Stop system-wide voice before starting chat voice.";return}
        micMessage="";voiceConsent=false;voiceCloud=cloud;focus.clearFocus();keyboard?.hide()
        if(!SpeechRecognizer.isRecognitionAvailable(ctx)){fallbackVoice(cloud);return}
        voice.start{command,reply->vm.submit(command,voiceCloud,ctx,reply)}
    }
    val micPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)beginVoice(voiceCloud) else micMessage="Microphone permission is off. Allow it in Android settings to use voice."
    }
    fun requestVoice(cloud:Boolean){
        voiceConsent=false;voiceCloud=cloud
        if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)beginVoice(cloud)
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun voiceTap(){
        if(systemStatus.active){JarvisVoiceService.stop(ctx);return}
        if(voice.active){voice.stop();vm.cancelCloud();return}
        if(vm.busy)return
        focus.clearFocus();keyboard?.hide()
        voiceConsent=true
    }
    LaunchedEffect(vm.cloudEnabled){if(!vm.cloudEnabled&&voice.active&&voiceCloud){voice.stop();vm.cancelCloud()}}
    LaunchedEffect(voiceRequest){if(voiceRequest>0){consumeVoiceRequest();focus.clearFocus();keyboard?.hide();if(!voice.active&&!systemStatus.active)voiceConsent=true}}
    // A deliberate tap on Send (or keyboard Send) submits exactly one message.
    // The ViewModel routes local commands first and uses Gemini only if a saved key is available.
    val sendEnabled = vm.historyReady && ChatComposerPolicy.canSend(input, vm.busy, voice.active, systemStatus.active)
    fun send(){
        if(!vm.historyReady)return
        val value = ChatComposerPolicy.outgoing(input, vm.busy, voice.active, systemStatus.active) ?: return
        input = ""
        focus.clearFocus()
        keyboard?.hide()
        vm.submit(value, useCloud = true, context = ctx)
    }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
        if(!keyboardVisible){
            Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Assistant",style=MaterialTheme.typography.headlineLarge);Text(if(!vm.hasApiKey)"Local commands" else "Local commands · Gemini chat",style=MaterialTheme.typography.bodySmall,color=Muted)}
                if(voice.active||systemStatus.active)StatusPill(if(systemStatus.active)if(systemStatus.wakePhrase)"Wake phrase" else "System voice" else "Listening",Mint)
            }
            if(!voice.active&&!systemStatus.active)Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Plan today" to "plan today","Learning session" to "run learning session","Recall memory" to "recall ","Ask with memory" to "ask with memory: ","Calendar" to "show calendar agenda","Camera" to "open camera","Projects" to "show projects").forEach{(label,value)->
                    SuggestionChip(onClick={input=value},label={Text(label)},shape=RoundedCornerShape(18.dp),
                        colors=SuggestionChipDefaults.suggestionChipColors(containerColor=Panel,labelColor=Ink))
                }
            }
        }
        if(!keyboardVisible || systemStatus.active){
            Surface(Modifier.fillMaxWidth().padding(vertical=4.dp),shape=RoundedCornerShape(20.dp),color=if(systemStatus.active)Color(0xFF233A34) else Panel,border=BorderStroke(1.dp,if(systemStatus.active)Mint.copy(alpha=.3f) else Outline)){
                Row(Modifier.fillMaxWidth().padding(11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    IconTile(R.drawable.ic_voice_wave,if(systemStatus.active)Mint else Lilac,40.dp)
                    Column(Modifier.weight(1f)){
                        Text("System-wide voice",fontWeight=FontWeight.SemiBold,fontSize=14.sp,color=if(systemStatus.active)Mint else Ink)
                        Text(if(systemStatus.active || systemStatus.detail != "System-wide voice is off.")systemStatus.detail else if(accessibilityConnected)"Ready · stays on across apps" else "Enable voice navigation in Accessibility",fontSize=12.sp,color=Muted)
                    }
                    if(systemStatus.active)TextButton(onClick={JarvisVoiceService.stop(ctx)}){Text("Stop")}
                    else Button(onClick={voiceConsent=true},enabled=!voice.active&&!vm.busy){Text(if(accessibilityConnected)"Start" else "Enable")}
                }
            }
        }
        if(systemStatus.active.not() && (voice.active || voice.detail.isNotBlank() || micMessage.isNotBlank())){
            Surface(Modifier.fillMaxWidth().padding(vertical=4.dp),shape=RoundedCornerShape(16.dp),color=if(voice.active)Color(0xFF342E49) else Panel){
                Column(Modifier.padding(horizontal=12.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(if(micMessage.isNotBlank())micMessage else voice.detail,fontSize=14.sp,color=if(voice.active)Lilac else Muted,fontWeight=FontWeight.Medium)
                    if(voice.active&&voice.transcript.isNotBlank())Text(voice.transcript,maxLines=2,fontSize=14.sp,color=Ink)
                    if(voice.active)Text("Tap the amber button or say ‘stop listening’ to end.",fontSize=11.sp,color=Muted)
                    if(!voice.active && voice.detail.contains("speech service",true))TextButton(onClick={fallbackVoice(false)}){Text("Use system voice input (local)")}
                }
            }
        }
        // Only the message list shrinks; the composer is measured independently of the keyboard.
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(9.dp),reverseLayout=true){
            items(vm.messages.reversed()){m->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(m.user)Arrangement.End else Arrangement.Start,verticalAlignment=Alignment.Top){
                    if(!m.user){OrbitMark(30.dp);Spacer(Modifier.width(8.dp))}
                    Surface(shape=if(m.user)RoundedCornerShape(topStart=19.dp,topEnd=19.dp,bottomStart=19.dp,bottomEnd=5.dp) else RoundedCornerShape(topStart=5.dp,topEnd=19.dp,bottomStart=19.dp,bottomEnd=19.dp),
                        color=if(m.user)Cream else Panel,contentColor=if(m.user)DarkInk else Ink,
                        border=if(m.user)null else BorderStroke(1.dp,Outline),modifier=Modifier.widthIn(max=320.dp)){
                        Text(m.text,Modifier.padding(horizontal=14.dp,vertical=12.dp),color=if(m.user)DarkInk else Ink,style=MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if(vm.busy)LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        if(vm.routineProgress.isNotBlank())Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(vm.routineProgress,modifier=Modifier.weight(1f),color=Mint,fontSize=12.sp)
            TextButton(onClick={vm.stopRoutine()}){Text("Stop")}
        }
        if(vm.hasApiKey)Text("Gemini uses your prompt and recent cloud turns. ‘ask with memory:’ also sends up to 3 relevant notes.",color=Muted,fontSize=11.sp,modifier=Modifier.padding(horizontal=6.dp,vertical=2.dp))
        Surface(Modifier.fillMaxWidth().padding(top=6.dp,bottom=6.dp),shape=RoundedCornerShape(24.dp),color=Panel,border=BorderStroke(1.dp,Outline)){
            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.Bottom){
                OutlinedTextField(value=input,onValueChange={input=it.take(ChatComposerPolicy.MAX_MESSAGE_LENGTH)},modifier=Modifier.weight(1f),placeholder={Text("Ask, plan, or create…",style=MaterialTheme.typography.bodyMedium)},maxLines=3,minLines=1,enabled=!voice.active&&!systemStatus.active,
                    shape=RoundedCornerShape(18.dp),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Send),keyboardActions=KeyboardActions(onSend={send()}),
                    colors=OutlinedTextFieldDefaults.colors(unfocusedBorderColor=Color.Transparent,focusedBorderColor=Color.Transparent))
                IconButton(onClick={send()},enabled=sendEnabled,modifier=Modifier.size(48.dp).clip(CircleShape).background(if(sendEnabled)Color(0xFF493020) else Color.Transparent)){
                    Icon(painterResource(R.drawable.ic_send),contentDescription="Send message",tint=if(sendEnabled)Orange else Muted.copy(alpha=.45f),modifier=Modifier.size(23.dp))
                }
                Box(Modifier.size(50.dp).clip(CircleShape).background(Brush.linearGradient(if(systemStatus.active||voice.active)listOf(Coral,Orange) else listOf(Cream,Orange)))
                    .clickable(enabled=systemStatus.active||voice.active||!vm.busy,onClick={voiceTap()}).semantics{contentDescription=if(voice.active||systemStatus.active)"End voice conversation" else "Start voice conversation"},contentAlignment=Alignment.Center){
                    Icon(painterResource(if(voice.active||systemStatus.active)R.drawable.ic_stop else R.drawable.ic_voice_wave),contentDescription=null,tint=DarkInk,modifier=Modifier.size(26.dp))
                }
            }
        }
    }
    if(voiceConsent)AlertDialog(onDismissRequest={voiceConsent=false},title={Text("Choose voice mode")},
        text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("System voice listens across apps through a visible microphone session. It uses your Android speech provider, understands natural local commands, can optionally plan additional requests with Gemini after you enable that setting, and stops on lock, timeout, or Stop. Accessibility must be enabled manually.")
            Button(onClick={requestSystemVoice()},modifier=Modifier.fillMaxWidth()){Text(if(accessibilityConnected)"Start system-wide voice" else "Enable voice navigation")}
            OutlinedButton(onClick={requestSystemVoice(true)},modifier=Modifier.fillMaxWidth()){Text("Start Hey Jarvis mode")}
            Text("Say “Hey Jarvis” and wait for “Yes, I’m listening” or the Speak now status. Or say “Hey Jarvis, open camera” in one turn. This visible English speech session lasts up to 10 minutes and stops on lock, silence or Stop. Offline recognition is preferred; the configured Android speech provider may use the network if offline speech is unavailable.",fontSize=12.sp,color=Muted)
            HorizontalDivider()
            Text("Chat voice answers questions in this app. With your Gemini key, approved questions and recent cloud turns are sent to Google. Chat voice stops when you leave.")
            OutlinedButton(onClick={requestVoice(vm.hasApiKey)},modifier=Modifier.fillMaxWidth()){Text(if(vm.hasApiKey)"Gemini conversation" else "Local chat voice")}
        }},
        confirmButton={TextButton(onClick={voiceConsent=false}){Text("Cancel")}})

}
@Composable private fun Projects(vm:AgentViewModel,addProject:()->Unit,addTask:(String)->Unit,delete:(Entry)->Unit) {
    val projects=vm.entries.filter{it.kind==Kind.PROJECT}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Projects")}
        if(!vm.storageReady)item{StorageNotice(vm)}
        item{Panel{
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
                IconTile(R.drawable.nav_projects,Lilac,48.dp)
                Column(Modifier.weight(1f)){
                    Text("${projects.size} projects",style=MaterialTheme.typography.headlineMedium)
                    Text("${vm.entries.count{it.kind==Kind.TASK&&!it.done}} open tasks",color=Muted,style=MaterialTheme.typography.bodySmall)
                }
            }
            Button(onClick=addProject,modifier=Modifier.fillMaxWidth()){Glyph(R.drawable.ui_add,tint=DarkInk,size=18.dp);Spacer(Modifier.width(7.dp));Text("New project")}
        }}
        if(projects.isEmpty())item{Empty("Add a project, such as Baloch Form or Memora.")}
        items(projects,key={it.id}){p->
            val related=vm.entries.filter{it.kind==Kind.TASK&&it.project.equals(p.title,true)}
            EntryCard(p,onDelete={delete(p)},children={
                val done=related.count{it.done}
                Text("$done / ${related.size} tasks complete",color=Lilac,style=MaterialTheme.typography.labelMedium)
                if(related.isNotEmpty())LinearProgressIndicator(progress={done.toFloat()/related.size},modifier=Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),color=Lilac,trackColor=Elevated)
                related.forEach{task->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=task.done,onCheckedChange={vm.complete(task,it)});Text(task.title,Modifier.weight(1f));TextButton(onClick={delete(task)}){Text("Delete",fontSize=12.sp)}}}
                OutlinedButton(onClick={addTask(p.title)}){Text("+ Project task")}
            })
        }
    }
}
@Composable private fun Memory(vm:AgentViewModel,add:()->Unit,delete:(Entry)->Unit){
    var search by rememberSaveable{mutableStateOf("")}
    var data by remember{mutableStateOf<List<Entry>>(emptyList())}
    LaunchedEffect(vm.entries,search){
        val rows=vm.entries
        if(search.isNotBlank())delay(180)
        data=withContext(Dispatchers.Default){if(search.isBlank())rows.filter{it.kind==Kind.MEMORY} else MemorySearch.rank(rows,search,15)}
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Memory")}
        if(!vm.storageReady)item{StorageNotice(vm)}
        item{Surface(shape=RoundedCornerShape(22.dp),color=Color(0xFF263B35),border=BorderStroke(1.dp,Color(0xFF3D514A))){
            Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
                    IconTile(R.drawable.nav_memory,Mint,48.dp)
                    Column(Modifier.weight(1f)){
                        Text("${vm.entries.count{it.kind==Kind.MEMORY}} saved memories",style=MaterialTheme.typography.titleLarge,color=Mint)
                        Text("Stored on this device",style=MaterialTheme.typography.bodySmall,color=Muted)
                    }
                }
                Button(onClick=add,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=DarkInk)){Text("Capture thought")}
            }
        }}
        item{OutlinedTextField(value=search,onValueChange={search=it},label={Text("Search memory")},leadingIcon={Glyph(R.drawable.ui_search,tint=Muted)},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp))}
        if(data.isEmpty())item{Empty("No matching memories.")}
        items(data,key={it.id}){e->EntryCard(e,onDelete={delete(e)})}
    }
}
@Composable private fun Inbox(groups:List<NotificationGroup>){
    val ctx=LocalContext.current
    var permitted by remember{mutableStateOf(NotificationMonitor.permitted(ctx))}
    val access=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){permitted=NotificationMonitor.permitted(ctx)}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Notification inbox","A private overview of active notifications")}
        item{Panel{PanelHeading(if(permitted)"Notification access enabled" else "Notification access is off",R.drawable.ui_bell,Sky)
            Text("Summaries use app names, counts and priority categories only. Message text, passwords and codes are never collected.",color=Muted,fontSize=14.sp)
            OutlinedButton(onClick={runCatching{access.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}}){Text("Manage notification access")}
            TextButton(onClick={permitted=NotificationMonitor.permitted(ctx)}){Text("Refresh permission")}
        }}
        if(permitted){
            item{Panel{PanelHeading("${groups.sumOf{it.count}} active notifications",R.drawable.ui_bell,Sky);Text("${groups.sumOf{it.important}} priority category",color=Muted)}}
            if(groups.isEmpty())item{Empty("No active notifications or listener not connected yet.")}
            items(groups){g->Panel{PanelHeading(g.app,R.drawable.ui_bell,Sky,"${g.count} active · ${g.important} priority category")}}
        }
    }
}
@Composable private fun DraftsScreen(vm:AgentViewModel,add:(Kind)->Unit,delete:(Entry)->Unit){
    val ctx=LocalContext.current
    val data=vm.entries.filter{it.kind in setOf(Kind.CONTENT,Kind.FOLLOW_UP)}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Draft studio","Content and client follow-ups")}
        if(!vm.storageReady)item{StorageNotice(vm)}
        item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={add(Kind.CONTENT)},modifier=Modifier.weight(1f)){Text("+ Content")};OutlinedButton(onClick={add(Kind.FOLLOW_UP)},modifier=Modifier.weight(1f)){Text("+ Follow-up")}}}
        if(data.isEmpty())item{Empty("Create a local template or ask the AI for a tailored draft.")}
        items(data,key={it.id}){e->EntryCard(e,onDone=if(e.kind==Kind.FOLLOW_UP) { done -> vm.complete(e,done) } else null,onDelete={delete(e)},onShare={PhoneTools.share(ctx,e.body.ifBlank{e.title})})}
    }
}
@Composable private fun RoutinesScreen(vm:AgentViewModel){
    val ctx=LocalContext.current
    val access by JarvisAccessibilityService.connected.collectAsState()
    val voiceStatus by JarvisVoiceService.status.collectAsState()
    var editing by remember{mutableStateOf<RoutineDefinition?>(null)}
    var deleting by remember{mutableStateOf<RoutineDefinition?>(null)}
    val enabled=!vm.busy&&!vm.routineCatalogBusy&&!voiceStatus.active
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Routines","Run up to five supported commands in sequence.")}
        if(!access)item{Panel{
            Text("Voice navigation is required to run routines.",color=Muted,fontSize=13.sp)
            OutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}){Text("Enable voice navigation")}
        }}
        item{Button(onClick={editing=RoutineDefinition("",emptyList())},enabled=enabled,modifier=Modifier.fillMaxWidth()){Text("New routine")}}
        if(vm.routineProgress.isNotBlank())item{Panel{Text(vm.routineProgress,color=Mint);LinearProgressIndicator(Modifier.fillMaxWidth());TextButton(onClick={vm.stopRoutine()}){Text("Stop routine")}}}
        items(vm.routines,key={RoutinePolicy.key(it.name)}){routine->
            Panel{
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconTile(R.drawable.ui_routine,Orange)
                    Spacer(Modifier.width(10.dp))
                    Text(routine.name,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                    Text(if(routine.builtIn)"Built-in" else "Saved",color=Muted,style=MaterialTheme.typography.labelSmall)
                }
                routine.commands.forEachIndexed{index,command->Text("${index+1}. $command",fontSize=13.sp,color=Muted)}
                Text("Say: run ${routine.name}",color=Mint,fontSize=12.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    Button(onClick={vm.previewRoutine(routine)},enabled=enabled&&access){Text("Run")}
                    if(!routine.builtIn){
                        TextButton(onClick={editing=routine},enabled=enabled){Text("Edit")}
                        TextButton(onClick={deleting=routine},enabled=enabled){Text("Delete")}
                    }
                }
            }
        }
    }
    editing?.let{routine->
        var name by remember(routine){mutableStateOf(routine.name)}
        var steps by remember(routine){mutableStateOf(routine.commands.joinToString("\n"))}
        var error by remember(routine){mutableStateOf("")}
        val replace=routine.name.takeIf{it.isNotBlank()}
        AlertDialog(onDismissRequest={if(!vm.routineCatalogBusy)editing=null},title={Text(if(replace==null)"New routine" else "Edit routine")},
            text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(name,{name=it.take(RoutinePolicy.MAX_NAME);error=""},label={Text("Routine name")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(steps,{steps=it.take(1200);error=""},label={Text("One command per line")},minLines=3,maxLines=5,modifier=Modifier.fillMaxWidth())
                Text("Example:\nset timer for 25 minutes\nset volume to 35 percent\nsearch YouTube for Python DSA",fontSize=12.sp,color=Muted)
                if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
            }},confirmButton={Button(enabled=!vm.routineCatalogBusy&&name.isNotBlank()&&steps.isNotBlank(),onClick={
                val definition=RoutineDefinition(RoutinePolicy.cleanName(name),steps.lines().map{it.trim()}.filter{it.isNotBlank()})
                vm.saveRoutine(definition,replace){err->if(err==null)editing=null else error=err}
            }){Text("Save")}},dismissButton={TextButton(onClick={editing=null},enabled=!vm.routineCatalogBusy){Text("Cancel")}})
    }
    deleting?.let{routine->AlertDialog(onDismissRequest={deleting=null},title={Text("Delete routine?")},text={Text(routine.name)},
        confirmButton={Button(onClick={vm.deleteRoutine(routine.name);deleting=null}){Text("Delete")}},
        dismissButton={TextButton(onClick={deleting=null}){Text("Cancel")}})}
}
@Composable private fun DeveloperScreen(vm:AgentViewModel){
    val ctx=LocalContext.current
    var input by rememberSaveable{mutableStateOf(vm.developerRepo)}
    var error by remember{mutableStateOf("")}
    var eventTitle by rememberSaveable{mutableStateOf("")}
    var eventTime by rememberSaveable{mutableStateOf<Long?>(null)}
    var eventDuration by rememberSaveable{mutableStateOf("30")}
    var eventStatus by remember{mutableStateOf("")}
    val permissions=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok)vm.refreshAgenda() else eventStatus="Calendar permission was denied."}
    fun open(path:String){
        val repo=RepoRef.parse(vm.developerRepo)?:return
        runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(repo.url+path)))}.onFailure{error="No browser or GitHub app available."}
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Developer","GitHub and calendar")}
        item{Panel{
            PanelHeading("GitHub repository",R.drawable.ui_code,Lilac)
            Text("Public repository details via GitHub API. Account authentication is not required; private repositories and write actions are not supported.",fontSize=13.sp,color=Muted)
            OutlinedTextField(input,{input=it.take(160);error=""},label={Text("Owner / repository")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Button(onClick={if(vm.setDeveloperRepo(input)){error="";vm.refreshRepo()}else error="Enter owner/repository or a GitHub repository URL."},enabled=!vm.repoBusy&&input.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Save & check repository")}
            if(error.isNotBlank())Text(error,color=Orange,fontSize=12.sp)
            if(vm.repoBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(vm.repoStatus.isNotBlank())Text(vm.repoStatus,fontSize=13.sp,color=Muted)
            vm.repoSummary?.let{summary->Text(summary.summary(),fontSize=14.sp)}
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton(onClick={open("")}){Text("Repository")}
                OutlinedButton(onClick={open("/issues")}){Text("Issues")}
                OutlinedButton(onClick={open("/pulls")}){Text("Pull requests")}
                OutlinedButton(onClick={open("/actions")}){Text("Actions")}
            }
        }}
        item{Panel{
            PanelHeading("Today's calendar",R.drawable.ui_calendar,Sky)
            Text("Read today's visible calendars only after permission. Event details stay local.",fontSize=13.sp,color=Muted)
            Button(onClick={if(CalendarTools.permitted(ctx))vm.refreshAgenda() else permissions.launch(Manifest.permission.READ_CALENDAR)},enabled=!vm.agendaBusy){Text(if(CalendarTools.permitted(ctx))"Refresh agenda" else "Allow calendar access")}
            if(vm.agendaBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(vm.agendaStatus.isNotBlank())Text(vm.agendaStatus,fontSize=13.sp,color=Muted)
            vm.agenda.forEach{event->
                Text(if(event.allDay)"All day" else Dates.label(event.start),color=Mint,fontSize=12.sp)
                Text(event.title,fontSize=15.sp)
            }
        }}
        item{Panel{
            PanelHeading("Create calendar event",R.drawable.ui_add,Orange)
            OutlinedTextField(eventTitle,{eventTitle=it.take(160)},label={Text("Event title")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedButton(onClick={
                val now=ZonedDateTime.now()
                DatePickerDialog(ctx,{_,y,m,d->
                    TimePickerDialog(ctx,{_,h,min->eventTime=LocalDateTime.of(y,m+1,d,h,min).atZone(now.zone).toInstant().toEpochMilli()},now.hour,now.minute,true).show()
                },now.year,now.monthValue-1,now.dayOfMonth).apply{datePicker.minDate=System.currentTimeMillis()}.show()
            }){Text(eventTime?.let{Dates.label(it)}?:"Choose event start")}
            OutlinedTextField(eventDuration,{eventDuration=it.filter(Char::isDigit).take(3)},label={Text("Duration in minutes (5–480)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
            Button(onClick={eventStatus=CalendarTools.draft(ctx,CalendarDraft(eventTitle.trim(),eventTime!!,eventDuration.toInt()))},enabled=eventTitle.isNotBlank()&&(eventTime?:0)>System.currentTimeMillis()&&(eventDuration.toIntOrNull()?:0) in 5..480){Text("Review in Calendar")}
            if(eventStatus.isNotBlank())Text(eventStatus,fontSize=13.sp,color=Muted)
            Text("Nothing is saved until you confirm in your calendar app.",fontSize=12.sp,color=Muted)
        }}
    }
}
@Composable private fun SettingsScreen(vm:AgentViewModel,permissions:()->Unit){
    val ctx=LocalContext.current
    var appName by rememberSaveable{mutableStateOf("")}
    var appStatus by remember{mutableStateOf("")}
    var available by remember{mutableStateOf<List<String>>(emptyList())}
    var showApps by remember{mutableStateOf(false)}
    var keyDialog by remember{mutableStateOf(false)}
    var removeDialog by remember{mutableStateOf(false)}
    var keyDraft by remember{mutableStateOf("")}
    var keyError by remember{mutableStateOf(false)}
    var clearHistoryDialog by remember{mutableStateOf(false)}
    fun roleHeld():Boolean=Build.VERSION.SDK_INT>=29&&runCatching{ctx.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)}.getOrDefault(false)
    var isDefaultAssistant by remember{mutableStateOf(roleHeld())}
    val roleLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){isDefaultAssistant=roleHeld()}
    fun requestDefault(){
        runCatching{
            if(Build.VERSION.SDK_INT>=29){
                val roles=ctx.getSystemService(RoleManager::class.java)
                if(roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)&&!roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)){
                    roleLauncher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT));return
                }
            }
            roleLauncher.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }.onFailure{appStatus="Open Android Settings → Apps → Choose default apps → Digital assistant app."}
    }
    fun closeKeyDialog(){keyDraft="";keyError=false;keyDialog=false}
    val manageKeyEnabled = !vm.credentialBusy && vm.credentialState != CredentialState.LOADING
    val cameraPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->appStatus=if(ok)"Flashlight permission allowed." else "Camera permission was not granted."}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=14.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        item{SectionTitle("Settings","Control your assistant and its access.")}
        item{Panel{
            PanelHeading("AI connection",R.drawable.nav_agent,Lilac)
            Text("Gemini API key",fontWeight=FontWeight.Medium)
            val keyStatus=when(vm.credentialState){
                CredentialState.LOADING->"Checking encrypted storage…"
                CredentialState.MISSING->"No API key saved"
                CredentialState.SAVED->"Saved securely on this device"
                CredentialState.UNAVAILABLE->"Saved key unavailable. Replace or remove it."
            }
            Text(keyStatus,color=if(vm.credentialState==CredentialState.SAVED)Mint else Muted,fontSize=14.sp)
            Text("Your key stays encrypted and hidden between app sessions.",color=Muted,fontSize=13.sp)
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Enable Gemini");Text("Off disables Gemini requests and retains your encrypted key.",color=Muted,fontSize=12.sp)}
                Switch(checked=vm.cloudEnabled,onCheckedChange=vm::changeCloudEnabled,enabled=vm.credentialState==CredentialState.SAVED&&!vm.credentialBusy)
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Dynamic voice with Gemini");Text("For unmatched system-wide voice requests, send only your spoken command (including names or search terms) to Gemini. Review and confirm proposed actions. No screen contents or history are sent.",color=Muted,fontSize=12.sp)}
                Switch(checked=vm.voiceCloudEnabled&&vm.cloudEnabled,onCheckedChange=vm::changeVoiceCloudEnabled,enabled=vm.hasApiKey)
            }
            Button(onClick={keyDraft="";keyError=false;keyDialog=true},enabled=manageKeyEnabled,modifier=Modifier.fillMaxWidth()){
                Text(if(vm.credentialState in setOf(CredentialState.SAVED,CredentialState.UNAVAILABLE))"Replace API key" else "Add API key")
            }
            if(vm.credentialState in setOf(CredentialState.SAVED,CredentialState.UNAVAILABLE)){
                OutlinedButton(onClick={removeDialog=true},enabled=manageKeyEnabled,modifier=Modifier.fillMaxWidth()){Text("Remove API key")}
            }
            OutlinedTextField(value=vm.aiModel,onValueChange={vm.aiModel=it.trim()},label={Text("Gemini model ID")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text("Send submits AI chat directly to Gemini with up to six recent cloud turns. Local commands stay on your device. API quota may apply. Voice cloud mode requires session consent.",color=Mint,fontSize=12.sp)
        }}
        item{Panel{
            PanelHeading("Phone controls",R.drawable.ic_voice_wave,Orange)
            Text(if(isDefaultAssistant)"Jarvis is your default digital assistant." else "Set Jarvis as your digital assistant to launch it from supported Android gestures.",fontSize=13.sp,color=Muted)
            OutlinedButton(onClick={requestDefault()}){Text(if(isDefaultAssistant)"Manage default assistant" else "Set as default assistant")}
            Text("Add Jarvis voice from the Quick Settings edit menu. It opens the voice chooser or stops an active session. It does not start a microphone secretly.",fontSize=13.sp,color=Muted)
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Screen understanding");Text("On request, find search fields and unique accessible controls in the active app. No screenshots or cloud upload.",color=Muted,fontSize=12.sp)}
                Switch(checked=vm.screenEnabled,onCheckedChange=vm::setScreenUnderstanding)
            }
            Text("Say “find Asim in WhatsApp”, or “read screen” → “tap option 1” → “confirm” during system voice.",fontSize=12.sp,color=Mint)
            Text("System-wide voice needs Android Accessibility access and microphone permission. Start the bounded session from the Agent tab.",fontSize=13.sp,color=Muted)
            OutlinedButton(onClick={runCatching{ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}}){Text("Manage voice navigation access")}
            OutlinedButton(onClick={appStatus=if(PhoneTools.pinVoiceShortcut(ctx))"Confirm the launcher prompt to add Voice agent to the home screen." else "Your launcher does not support pinned shortcuts."}){Text("Add voice button to home screen")}
            OutlinedButton(onClick={cameraPermission.launch(Manifest.permission.CAMERA)}){Text("Allow flashlight control")}
            Text("Use the amber voice button to launch apps, search the web, change media volume, or open system settings.",color=Muted,fontSize=13.sp)
            Text("Launch supported settings and installed apps. Android permissions still apply.",color=Muted)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                PhoneTools.systemNames.forEach{n->OutlinedButton(onClick={appStatus=if(PhoneTools.launch(ctx,n))"Opened $n" else "Unavailable: $n"}){Text(n)}}
            }
            OutlinedTextField(value=appName,onValueChange={appName=it},label={Text("Installed app name")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            Button(onClick={appStatus=if(PhoneTools.launch(ctx,appName))"Opened $appName" else "App unavailable"},enabled=appName.isNotBlank()){Text("Open app")}
            TextButton(onClick={available=PhoneTools.installedNames(ctx);showApps=true}){Text("Browse installed apps")}
            if(appStatus.isNotBlank())Text(appStatus,color=Mint)
        }}
        item{Panel{PanelHeading("Privacy & reminders",R.drawable.ui_lock,Mint)
            Text("Planner text, routines, saved conversations and API keys are encrypted on this device. Dates and item types remain local database metadata. Voice transcription and speech playback use your Android providers.",color=Muted,fontSize=14.sp)
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Screen privacy");Text("Blocks ordinary screenshots and recent-app previews. Key entry is always protected.",color=Muted,fontSize=12.sp)}
                Switch(checked=vm.screenPrivacy,onCheckedChange={enabled->vm.changeScreenPrivacy(enabled);(ctx as? MainActivity)?.applyScreenPrivacy(enabled)})
            }
            Text(if(vm.storageUnavailable)"Encrypted planner unavailable. Existing data has not been reset." else if(vm.storageReady)"Encrypted planner available" else "Checking local storage…",color=if(vm.storageUnavailable)Coral else Mint,fontSize=13.sp)
            if(vm.storageUnavailable)OutlinedButton(onClick=vm::reload){Text("Retry storage check")}
            OutlinedButton(onClick={runCatching{ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)))}}){Text("Manage app permissions")}
            Text("Reminders are approximate; Android battery optimization can delay delivery.",color=Muted,fontSize=12.sp)
            OutlinedButton(onClick=permissions){Text("Allow reminder notifications")}
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Save conversation");Text("Encrypted on-device chat archive, latest 100 messages. Restored history is not automatically sent to Gemini.",fontSize=12.sp,color=Muted)}
                Switch(checked=vm.saveHistory,onCheckedChange=vm::setHistory,enabled=vm.historyReady&&!vm.busy)
            }
            if(vm.historyUnavailable)Text("Archive unavailable. Clear the conversation to recover.",color=Orange,fontSize=12.sp)
            TextButton(onClick={clearHistoryDialog=true},enabled=vm.historyReady&&!vm.busy){Text("Clear assistant conversation")}
            Text("Version 1.2.0 · Hardened personal release candidate",color=Muted,fontSize=12.sp)
        }}
    }
    if(clearHistoryDialog)AlertDialog(onDismissRequest={clearHistoryDialog=false},title={Text("Clear conversation?")},text={Text("Remove locally saved chat history and recent cloud context. Your projects, reminders and saved memories remain.")},confirmButton={Button(onClick={vm.clearChat();clearHistoryDialog=false}){Text("Clear")}},dismissButton={TextButton(onClick={clearHistoryDialog=false}){Text("Cancel")}})
    if(keyDialog)AlertDialog(
        onDismissRequest={if(!vm.credentialBusy)closeKeyDialog()},
        properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn,dismissOnBackPress=!vm.credentialBusy,dismissOnClickOutside=!vm.credentialBusy),
        title={Text(if(vm.credentialState==CredentialState.MISSING)"Add API key" else "Replace API key")},
        text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("Enter your Gemini API key. It will be encrypted on this device. Your saved key is never displayed here.")
            OutlinedTextField(value=keyDraft,onValueChange={keyDraft=it.take(1024);keyError=false},
                label={Text("Gemini API key")},visualTransformation=PasswordVisualTransformation(),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,autoCorrectEnabled=false,imeAction=ImeAction.Done),
                singleLine=true,enabled=!vm.credentialBusy,modifier=Modifier.fillMaxWidth(),isError=keyError,
                supportingText={if(keyError)Text("Could not save the key. Check the value and try again.")})
            if(vm.credentialBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
        }},
        confirmButton={Button(onClick={vm.saveApiKey(keyDraft){ok->if(ok)closeKeyDialog() else keyError=true}},enabled=keyDraft.isNotBlank()&&!vm.credentialBusy){Text("Save securely")}},
        dismissButton={TextButton(onClick={closeKeyDialog()},enabled=!vm.credentialBusy){Text("Cancel")}}
    )
    if(removeDialog)AlertDialog(onDismissRequest={if(!vm.credentialBusy)removeDialog=false},
        title={Text("Remove API key?")},
        text={Text("Jarvis will remove the saved credential from this device. Gemini will be disabled until you add a key again. Your tasks, memory and projects remain unchanged.")},
        confirmButton={Button(onClick={vm.removeApiKey{ok->if(ok)removeDialog=false}},enabled=!vm.credentialBusy){Text("Remove")}},
        dismissButton={TextButton(onClick={removeDialog=false},enabled=!vm.credentialBusy){Text("Cancel")}})
    if(showApps)AlertDialog(onDismissRequest={showApps=false},title={Text("Installed applications")},text={
        Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){available.forEach{n->TextButton(onClick={appName=n;showApps=false}){Text(n)}}}
    },confirmButton={TextButton(onClick={showApps=false}){Text("Close")}})
}

@Composable private fun EntryDialog(kind:Kind,initialProject:String,projects:List<String>,cancel:()->Unit,save:(String,String,String,Long?)->Unit){
    val ctx=LocalContext.current
    var title by remember(kind){mutableStateOf("")}
    var body by remember(kind){mutableStateOf("")}
    var project by remember(kind){mutableStateOf(initialProject)}
    var due by remember(kind){mutableStateOf<Long?>(null)}
    var expanded by remember{mutableStateOf(false)}
    val draft=kind in setOf(Kind.CONTENT,Kind.FOLLOW_UP)
    AlertDialog(onDismissRequest=cancel,title={Text("New "+kind.name.lowercase().replace('_',' '))},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            OutlinedTextField(value=title,onValueChange={title=it.take(300)},label={Text(if(draft)"Topic or client" else "Title")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            if(draft)OutlinedButton(onClick={body=if(kind==Kind.CONTENT)Drafts.content(title) else Drafts.followUp(title)},enabled=title.isNotBlank()){Text("Generate local template")}
            OutlinedTextField(value=body,onValueChange={body=it.take(12000)},label={Text(if(draft)"Editable draft" else "Details (optional)")},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=7)
            if(kind==Kind.TASK){
                Box{OutlinedButton(onClick={expanded=true}){Text(project.ifBlank{"Choose project (optional)"})}
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                        DropdownMenuItem(text={Text("No project")},onClick={project="";expanded=false})
                        projects.distinct().forEach{p->DropdownMenuItem(text={Text(p)},onClick={project=p;expanded=false})}
                    }}
            }
            if(kind in setOf(Kind.REMINDER,Kind.TASK,Kind.FOLLOW_UP)){
                OutlinedButton(onClick={
                    val now=ZonedDateTime.now()
                    DatePickerDialog(ctx,{_,y,m,d->
                        TimePickerDialog(ctx,{_,h,min->due=LocalDateTime.of(y,m+1,d,h,min).atZone(now.zone).toInstant().toEpochMilli()},now.hour,now.minute,true).show()
                    },now.year,now.monthValue-1,now.dayOfMonth).apply{datePicker.minDate=System.currentTimeMillis()}.show()
                }){Text(due?.let{Dates.label(it)}?:if(kind==Kind.REMINDER)"Choose date and time" else "Set deadline (optional)")}
                if(kind==Kind.REMINDER)Text("Delivery may be delayed by Android battery restrictions.",fontSize=12.sp,color=Muted) else if(due!=null)TextButton(onClick={due=null}){Text("Remove deadline")}
            }
        }}, confirmButton={Button(onClick={save(title,body,project,due)},enabled=title.isNotBlank()&&(kind!=Kind.REMINDER||(due?:0)>System.currentTimeMillis())&&(due==null||due!!>System.currentTimeMillis())&&(!draft||body.isNotBlank())){Text("Save")}},
        dismissButton={TextButton(onClick=cancel){Text("Cancel")}})
}

