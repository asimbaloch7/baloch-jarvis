package com.balochcoder.assistant.platform

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.balochcoder.assistant.domain.WakePhraseGate
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collect

/** Visible, explicitly started foreground service. Does not start at boot or restart itself. */
class JarvisVoiceService:Service(){
    data class Status(val active:Boolean=false,val detail:String="System-wide voice is off.",val wakePhrase:Boolean=false)
    companion object {
        private const val CHANNEL="jarvis_voice_session"
        private const val NOTIFICATION=3001
        private const val START="com.balochcoder.assistant.jarvis.START_VOICE"
        private const val STOP="com.balochcoder.assistant.jarvis.STOP_VOICE"
        private const val WAKE_MODE="wake_phrase_mode"
        private val state=MutableStateFlow(Status())
        val status=state.asStateFlow()
        private val changes=MutableStateFlow(0L)
        val dataRevision=changes.asStateFlow()
        private fun notificationAvailable(context:Context):Boolean {
            val nm=context.getSystemService(NotificationManager::class.java)
            return nm.areNotificationsEnabled() &&
                (nm.getNotificationChannel(CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_LOW)!=NotificationManager.IMPORTANCE_NONE &&
                (Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
        }
        fun start(context:Context,wakePhrase:Boolean=false):String? {
            if(state.value.active)return null
            if(!JarvisAccessibilityService.connected.value)return "Enable Baloch Jarvis voice navigation in Accessibility first."
            if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return "Microphone permission required."
            if(!notificationAvailable(context))return "Allow Jarvis notifications and its microphone-session notification channel first."
            if(!PhoneTools.unlocked(context))return "Unlock your phone manually first."
            return try{context.startForegroundService(Intent(context,JarvisVoiceService::class.java).setAction(START).putExtra(WAKE_MODE,wakePhrase));null}catch(_:Exception){"Android could not start the microphone session. Open Jarvis and try again."}
        }
        fun stop(context:Context){context.stopService(Intent(context,JarvisVoiceService::class.java))}
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var dispatcher:JarvisCommandDispatcher
    private var voice:VoiceSession?=null
    private var commandJob:Job?=null
    private var terminating=false
    private var wakeMode=false
    private val wakeGate=WakePhraseGate()
    private var started=false
    private var receiverRegistered=false
    private val screenOff=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){if(intent?.action==Intent.ACTION_SCREEN_OFF)finish("Screen locked or off. System voice ended.")}
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        dispatcher=JarvisCommandDispatcher(this)
        val filter=IntentFilter(Intent.ACTION_SCREEN_OFF)
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenOff,filter,Context.RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(screenOff,filter)
        receiverRegistered=true
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        if(intent?.action==STOP){finish("System voice stopped.");return START_NOT_STICKY}
        if(intent?.action!=START){stopSelf();return START_NOT_STICKY}
        if(started)return START_NOT_STICKY
        started=true
        wakeMode=intent.getBooleanExtra(WAKE_MODE,false)
        try{
            val nm=getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL,"Jarvis microphone session",NotificationManager.IMPORTANCE_LOW))
            val notification=notification()
            if(Build.VERSION.SDK_INT>=30)startForeground(NOTIFICATION,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(NOTIFICATION,notification)
        }catch(_:Exception){finish("Microphone session could not be started.");return START_NOT_STICKY}
        if(!notificationAvailable(this)||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){finish("Microphone or visible notification access is off.");return START_NOT_STICKY}
        if(!JarvisAccessibilityService.connected.value || JarvisAccessibilityService.current()?.unlocked()!=true){
            finish("Enable voice navigation and unlock the phone first.");return START_NOT_STICKY
        }
        state.value=Status(true,if(wakeMode)"Waiting for Hey Jarvis. Say stop listening to end." else "System voice on. Speak across apps or say stop listening.",wakeMode)
        // Wake phrase is a gate on recognized speech, not a background hotword detector.
        val minutes=if(wakeMode)10 else 30
        scope.launch{delay(minutes*60*1000L);finish("$minutes-minute voice session ended. Start another session when needed.")}
        scope.launch{JarvisAccessibilityService.connected.collect{if(!it)finish("Voice navigation was disabled.")}}
        scope.launch{
            while(isActive&&!terminating){
                delay(1000)
                if(!sessionAllowed())finish("Voice ended: phone locked or required access removed.")
            }
        }
        voice=VoiceSession(this,maxSilenceRetries=12,onStopped={message->finish(message)},preferOnDevice=true,allowTurn={sessionAllowed()})
        voice?.start{utterance,reply->
            if(!sessionAllowed()){finish("Voice access ended.");return@start}
            if(terminating||commandJob?.isActive==true){reply("Wait for the previous command.",false);return@start}
            var command=utterance
            if(wakeMode) when(val decision=wakeGate.accept(utterance,SystemClock.elapsedRealtime())){
                WakePhraseGate.Decision.Ignore->{state.value=Status(true,"Waiting for Hey Jarvis.",true);reply("",false);return@start}
                WakePhraseGate.Decision.Acknowledge->{state.value=Status(true,"Wake phrase heard. Speak one command.",true);reply("I'm listening.",false);return@start}
                WakePhraseGate.Decision.Stop->{finish("System voice stopped.");return@start}
                is WakePhraseGate.Decision.Command->command=decision.text
            }
            commandJob=scope.launch{
                state.value=Status(true,"Processing a voice command…",wakeMode)
                val result=try{withTimeout(25_000){dispatcher.dispatch(command)}}catch(e:TimeoutCancellationException){JarvisCommandDispatcher.Result("Command timed out. Try a shorter command.")}catch(e:CancellationException){throw e}catch(_:Exception){JarvisCommandDispatcher.Result("Android could not perform that command.")}
                if(result.changedData)changes.value=changes.value+1
                if(!sessionAllowed()){finish("Voice access ended.");return@launch}
                if(result.end){finish(result.spoken)}else{
                    state.value=Status(true,if(wakeMode)"Waiting for Hey Jarvis." else "System voice on. Speak your next command.",wakeMode)
                    val response=if(wakeMode&&result.confirmationPending)result.spoken+" Start your confirmation with Hey Jarvis." else result.spoken
                    reply(response,false)
                }
            }
        }
        return START_NOT_STICKY
    }
    private fun sessionAllowed()=!terminating&&PhoneTools.unlocked(this)&&JarvisAccessibilityService.connected.value&&notificationAvailable(this)&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    private fun notification():Notification {
        val immutable=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open=PendingIntent.getActivity(this,3002,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),immutable)
        val stop=PendingIntent.getService(this,3003,Intent(this,JarvisVoiceService::class.java).setAction(STOP),immutable)
        return Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_orbit).setContentTitle("Baloch Jarvis · Voice active")
            .setContentText(if(wakeMode)"Waiting for Hey Jarvis. Say stop listening or tap Stop." else "Listening across apps. Say stop listening or tap Stop.")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null,"Stop",stop).build()).build()
    }
    private fun finish(message:String){
        if(terminating)return
        terminating=true
        state.value=Status(false,message)
        dispatcher.clear();wakeGate.clear()
        commandJob?.cancel()
        voice?.close();voice=null
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()
    }
    override fun onDestroy(){
        if(!terminating){terminating=true;state.value=Status(false,"System voice ended.")}
        voice?.close();voice=null
        dispatcher.clear();wakeGate.clear();scope.cancel()
        if(receiverRegistered)runCatching{unregisterReceiver(screenOff)}
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
