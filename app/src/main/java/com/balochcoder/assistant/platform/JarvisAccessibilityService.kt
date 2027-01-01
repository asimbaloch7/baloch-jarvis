package com.balochcoder.assistant.platform

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.content.pm.PackageManager
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.domain.SystemCommand
import com.balochcoder.assistant.domain.SystemCommands
import com.balochcoder.assistant.domain.ScreenPolicy
import com.balochcoder.assistant.domain.ScreenSnapshot
import com.balochcoder.assistant.data.AssistantPreferences
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.util.ArrayDeque

/** User enabled. No screen traversal occurs on accessibility events; only explicit commands query nodes. */
class JarvisAccessibilityService: AccessibilityService() {
    companion object {
        private var instance:JarvisAccessibilityService?=null
        private val connectedState=MutableStateFlow(false)
        val connected=connectedState.asStateFlow()
        // Accessed only on the main thread.
        fun current()=instance
        private const val MAX_NODES=400
        private val browsers=setOf("com.android.chrome","com.sec.android.app.sbrowser","org.mozilla.firefox","com.microsoft.emmx","com.brave.browser","com.chrome.beta")
    }
    override fun onServiceConnected(){super.onServiceConnected();instance=this;connectedState.value=true}
    override fun onAccessibilityEvent(event:AccessibilityEvent?){ /* Intentionally no screen collection. */ }
    override fun onInterrupt(){}
    override fun onUnbind(intent:Intent?):Boolean{disconnect();return super.onUnbind(intent)}
    override fun onDestroy(){disconnect();super.onDestroy()}
    private fun disconnect(){if(instance===this){instance=null;connectedState.value=false}}
    fun unlocked():Boolean{
        val keys=getSystemService(KeyguardManager::class.java)
        return !keys.isKeyguardLocked&&!keys.isDeviceLocked&&getSystemService(PowerManager::class.java).isInteractive
    }
    fun windowScope():String?=rootInActiveWindow?.let{root->try{"${root.packageName}:${root.windowId}"}finally{release(root)}}
    private fun packageNameOfWindow():String?=rootInActiveWindow?.let{try{it.packageName?.toString()}finally{release(it)}}
    private fun protectedPackage(pkg:String?):Boolean = pkg==null || pkg==packageName || pkg=="com.android.settings" || pkg=="com.android.systemui" ||
        pkg.contains("permissioncontroller") || pkg.contains("packageinstaller") || pkg.contains("credential") ||
        pkg.contains("wallet") || pkg.contains("banking") || pkg.contains("authenticator") || pkg.contains("passwordmanager") || pkg.contains("passkey") || pkg.contains("finance")
    @Suppress("DEPRECATION")
    private fun release(node:AccessibilityNodeInfo?){if(android.os.Build.VERSION.SDK_INT<33)node?.recycle()}
    private data class Inspection(val nodes:List<AccessibilityNodeInfo>,val privateScreen:Boolean,val truncated:Boolean)
    /** Bound work and retain nodes only in the synchronous command. No logging or network transfer. */
    private fun inspect(root:AccessibilityNodeInfo):Inspection{
        val q=ArrayDeque<AccessibilityNodeInfo>();q.add(root)
        val nodes=ArrayList<AccessibilityNodeInfo>();var sensitive=false;var omitted=false
        while(q.isNotEmpty()&&nodes.size<MAX_NODES){
            val n=q.removeFirst();nodes.add(n)
            if(n.isVisibleToUser){
                if(n.isPassword||(android.os.Build.VERSION.SDK_INT>=34&&n.isAccessibilityDataSensitive))sensitive=true
                val label=(n.text?.toString().orEmpty()+" "+n.contentDescription?.toString().orEmpty()).trim()
                if(label.length<=120&&Regex("(?i)^(enter (your )?(password|pin|passcode)|verify your identity|confirm (your )?password|payment details|enter verification code|enter security code|security verification)$").matches(label))sensitive=true
            }
            val capacity=MAX_NODES-nodes.size-q.size
            if(n.childCount>capacity)omitted=true
            for(i in 0 until minOf(n.childCount,capacity.coerceAtLeast(0)))n.getChild(i)?.let(q::add)
        }
        val truncated=omitted||nodes.size>=MAX_NODES||q.isNotEmpty()
        while(q.isNotEmpty())release(q.removeFirst())
        return Inspection(nodes,sensitive,truncated)
    }
    private fun clickLabels(labels:Set<String>,onlyPackage:Set<String>?=null,allowProtectedPackage:Boolean=false,prefixes:Set<String> = emptySet()):String{
        if(!unlocked())return "Unlock the phone manually first."
        val root=rootInActiveWindow?:return "No active screen is available."
        val pkg=root.packageName?.toString()
        if((onlyPackage!=null && pkg !in onlyPackage)||(!allowProtectedPackage&&protectedPackage(pkg))){release(root);return "This screen needs manual interaction."}
        val view=inspect(root)
        try{
            if(view.privateScreen||view.truncated)return "Please use sensitive or complex screens manually."
            fun matches(value:CharSequence?):Boolean{
                val text=value?.toString()?.trim()?.lowercase(java.util.Locale.ROOT)?:return false
                return text in labels||prefixes.any{text.startsWith(it)}
            }
            val candidates=view.nodes.filter{it.isVisibleToUser&&it.isEnabled&&!it.isPassword&&(matches(it.text)||matches(it.contentDescription))}
            val actionable=ArrayList<AccessibilityNodeInfo>()
            val parents=ArrayList<AccessibilityNodeInfo>()
            try{
                for(node in candidates.take(12)){
                    var current:AccessibilityNodeInfo?=node
                    for(i in 0..5){
                        val choice=current?:break
                        if(choice.isPassword||!choice.isVisibleToUser||!choice.isEnabled)break
                        if(choice.isClickable){if(actionable.none{it==choice})actionable.add(choice);break}
                        current=choice.parent?.also(parents::add)
                    }
                }
                if(view.truncated||candidates.size>12)return "The screen is complex. Scroll to the control and try again."
                if(actionable.size>1)return "More than one matching control is visible. Use a more specific label."
                val action=actionable.singleOrNull()?:return "No unique matching button is visible."
                if(!unlocked() || packageNameOfWindow()!=pkg || !action.refresh())return "The screen changed. Repeat your command."
                return if(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))"Control activated." else "Android did not accept the click."
            }finally{parents.forEach(::release)}
        }finally{view.nodes.forEach(::release)}
    }
    /** Local user-requested screen controls, not screenshots, arbitrary content or background surveillance. */
    fun screenSnapshot():ScreenSnapshot?{
        if(!AssistantPreferences(this).screenEnabled||!unlocked())return null
        val root=rootInActiveWindow?:return null
        val pkg=root.packageName?.toString()
        if(protectedPackage(pkg)||pkg==packageName){release(root);return null}
        val scope="$pkg:${root.windowId}"
        val view=inspect(root)
        try{
            if(view.privateScreen||view.truncated)return null
            val labels=ScreenPolicy.labels(view.nodes.filter{it.isVisibleToUser&&it.isEnabled&&it.isClickable&&!it.isEditable&&!it.isPassword}
                .mapNotNull{node->(node.contentDescription?.toString()?.takeIf{it.isNotBlank()}?:node.text?.toString())})
            val name=runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg!!,0)).toString().take(80)}.getOrDefault("Current app")
            return ScreenSnapshot(scope,name,labels,SystemClock.elapsedRealtime())
        }finally{view.nodes.forEach(::release)}
    }
    fun tap(label:String):String{
        if(SystemCommands.protectedLabel(label))return "For security, interact with that control manually."
        return clickLabels(setOf(label.lowercase(java.util.Locale.ROOT)))
    }
    fun dictate(text:String):String{
        if(!unlocked())return "Unlock the phone manually first."
        if(SystemCommands.protectedDictation(text))return "Don't dictate passwords, codes or payment information."
        val root=rootInActiveWindow?:return "No active editable field."
        if(protectedPackage(root.packageName?.toString())){release(root);return "Use this protected screen manually."}
        val pkg=root.packageName?.toString()
        val view=inspect(root)
        try{
            if(view.privateScreen||view.truncated)return "Use this sensitive or complex screen manually."
            val node=view.nodes.singleOrNull{it.isVisibleToUser&&it.isFocused&&it.isEditable&&it.isEnabled&&!it.isPassword}
                ?:return "Tap or focus an ordinary text field first."
            val desc=(node.hintText?.toString().orEmpty()+" "+node.contentDescription?.toString().orEmpty())
            if(SystemCommands.protectedLabel(desc))return "Use that field manually."
            val args=Bundle().apply{putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text)}
            if(!unlocked()||packageNameOfWindow()!=pkg||!node.refresh()||!node.isFocused||node.isPassword)return "The text field changed. Repeat your command."
            return if(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))"Text entered. It has not been sent." else "This field does not accept voice dictation."
        }finally{view.nodes.forEach(::release)}
    }
    suspend fun scroll(direction:SystemCommand.Direction):String{
        if(!unlocked()||protectedPackage(packageNameOfWindow()))return "Use this screen manually."
        val root=rootInActiveWindow?:return "No active screen."
        val view=inspect(root)
        val blocked=view.privateScreen||view.truncated
        view.nodes.forEach(::release)
        if(blocked)return "Use this sensitive screen manually."
        val display=resources.displayMetrics;val w=display.widthPixels.toFloat();val h=display.heightPixels.toFloat()
        val path=Path()
        when(direction){
            SystemCommand.Direction.DOWN->{path.moveTo(w*.5f,h*.75f);path.lineTo(w*.5f,h*.33f)}
            SystemCommand.Direction.UP->{path.moveTo(w*.5f,h*.33f);path.lineTo(w*.5f,h*.75f)}
            SystemCommand.Direction.LEFT->{path.moveTo(w*.8f,h*.5f);path.lineTo(w*.2f,h*.5f)}
            SystemCommand.Direction.RIGHT->{path.moveTo(w*.2f,h*.5f);path.lineTo(w*.8f,h*.5f)}
        }
        val gesture=GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,390)).build()
        val done=withTimeoutOrNull(1500){suspendCancellableCoroutine<Boolean>{cont->
            val accepted=dispatchGesture(gesture,object:GestureResultCallback(){
                override fun onCompleted(gestureDescription:GestureDescription?){if(cont.isActive)cont.resume(true)}
                override fun onCancelled(gestureDescription:GestureDescription?){if(cont.isActive)cont.resume(false)}
            },null)
            if(!accepted&&cont.isActive)cont.resume(false)
        }}?:false
        return if(done)"Scrolled." else "Android did not complete that gesture."
    }
    fun global(action:Int,label:String):String{
        if(!unlocked())return "Unlock the phone manually first."
        return if(performGlobalAction(action))label else "Android did not accept that action."
    }
    fun back()=global(GLOBAL_ACTION_BACK,"Went back.")
    fun home()=global(GLOBAL_ACTION_HOME,"Opened Home. The app is not force-stopped.")
    fun recents()=global(GLOBAL_ACTION_RECENTS,"Opened recent apps.")
    fun notifications()=global(GLOBAL_ACTION_NOTIFICATIONS,"Opened notification shade.")
    fun quickSettings()=global(GLOBAL_ACTION_QUICK_SETTINGS,"Opened quick settings.")
    fun assistant():String{
        if(!unlocked())return "Unlock the phone manually first."
        return try{startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP));"Opening Baloch Jarvis."}catch(_:Exception){"Android blocked opening the assistant."}
    }
    suspend fun closeAllApps():String{
        if(!unlocked()||!performGlobalAction(GLOBAL_ACTION_RECENTS))return "Unable to open recent apps."
        val homePackages=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY).map{it.activityInfo.packageName}.toSet()+setOf("com.sec.android.app.launcher","com.android.systemui")
        repeat(4){
            delay(450)
            val result=clickLabels(setOf("close all","clear all","close all apps","clear all recent apps"),homePackages,true)
            if(result=="Control activated.")return "Requested clearing recent apps. Android may keep system services running."
        }
        return "Recent apps are open, but the Close all control was unavailable. Use the on-screen control manually."
    }
    suspend fun closeAllTabs():String{
        if(!unlocked()||packageNameOfWindow() !in browsers)return "Open a supported browser first. Closing tabs is separate from closing apps."
        val current=setOf(packageNameOfWindow() ?: return "Browser unavailable.")
        fun close()=clickLabels(setOf("close all tabs","close all open tabs","close all"),current)
        if(close()=="Control activated.")return "Requested closing tabs. Review any browser confirmation."
        val switch=clickLabels(setOf("switch or close tabs","tabs","tab switcher","open tabs","tab overview"),current,prefixes=setOf("switch or close tabs,"))
        if(switch!="Control activated.")return "I couldn't find the browser tab switcher. Say tap followed by its exact visible label."
        delay(650)
        if(close()=="Control activated.")return "Requested closing tabs. Review any browser confirmation."
        if(clickLabels(setOf("more options","more","menu"),current)=="Control activated."){
            delay(300)
            if(close()=="Control activated.")return "Requested closing tabs. Review any browser confirmation."
        }
        return "Tab overview is open. This browser did not expose a unique Close all tabs control."
    }
    fun device(command:com.balochcoder.assistant.domain.DeviceCommand):PhoneTools.Result{
        if(!unlocked())return PhoneTools.Result("Unlock the phone manually first.",success=false)
        // System-bound accessibility service is used for the direct user-requested activity launch.
        return PhoneTools.execute(this,command)
    }
}
