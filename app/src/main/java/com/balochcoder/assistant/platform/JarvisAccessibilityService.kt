package com.balochcoder.assistant.platform

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.content.pm.PackageManager
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.domain.SystemCommand
import com.balochcoder.assistant.domain.SystemCommands
import com.balochcoder.assistant.domain.ScreenPolicy
import com.balochcoder.assistant.domain.ScreenSnapshot
import com.balochcoder.assistant.domain.SearchSurfacePolicy
import com.balochcoder.assistant.domain.VoicePlanPolicy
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
        private const val MAX_SURFACE_NODES=900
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
    /** A keyboard can temporarily own the active window. Only use the unique focused application underneath it. */
    private fun activeRoot():AccessibilityNodeInfo? {
        val root=rootInActiveWindow?:return null
        val active=root.window
        val isKeyboard=active?.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD
        if(android.os.Build.VERSION.SDK_INT<33)active?.recycle()
        if(!isKeyboard)return root
        val all=windows.orEmpty()
        try {
            val apps=all.filter{it.type==AccessibilityWindowInfo.TYPE_APPLICATION&&(it.isFocused||it.isActive)}
            if(apps.size!=1){release(root);return null}
            val app=apps.single().root
            release(root)
            return app
        }finally{
            if(android.os.Build.VERSION.SDK_INT<33)all.forEach{it.recycle()}
        }
    }
    private fun dataSensitive(node:AccessibilityNodeInfo)=android.os.Build.VERSION.SDK_INT>=34&&node.isAccessibilityDataSensitive
    private fun ordinary(node:AccessibilityNodeInfo,pkg:String)=node.packageName?.toString()==pkg&&node.isVisibleToUser&&node.isEnabled&&!node.isPassword&&!dataSensitive(node)
    private fun supports(node:AccessibilityNodeInfo,id:Int)=node.actionList.any{it.id==id}
    private fun bounds(node:AccessibilityNodeInfo)=Rect().also(node::getBoundsInScreen)
    fun windowScope():String?=activeRoot()?.let{root->try{"${root.packageName}:${root.windowId}"}finally{release(root)}}
    private fun packageNameOfWindow():String?=activeRoot()?.let{try{it.packageName?.toString()}finally{release(it)}}
    private fun protectedPackage(pkg:String?):Boolean = pkg==null || pkg==packageName || pkg=="com.balochcoder.assistant.jarvis" || pkg.startsWith("com.balochcoder.assistant.jarvis.") || pkg=="com.android.settings" || pkg=="com.android.systemui" ||
        pkg.contains("permissioncontroller") || pkg.contains("packageinstaller") || pkg.contains("credential") ||
        pkg.contains("wallet") || pkg.contains("banking") || pkg.contains("authenticator") || pkg.contains("passwordmanager") || pkg.contains("passkey") || pkg.contains("finance")
    @Suppress("DEPRECATION")
    private fun release(node:AccessibilityNodeInfo?){if(android.os.Build.VERSION.SDK_INT<33)node?.recycle()}
    private data class Inspection(val nodes:List<AccessibilityNodeInfo>,val privateScreen:Boolean,val truncated:Boolean)
    /** Bound work and retain nodes only in the synchronous command. No logging or network transfer. */
    private fun inspect(root:AccessibilityNodeInfo,surface:Boolean=false):Inspection{
        val limit=if(surface)MAX_SURFACE_NODES else MAX_NODES
        val q=ArrayDeque<AccessibilityNodeInfo>();q.add(root)
        val nodes=ArrayList<AccessibilityNodeInfo>();var sensitive=false;var omitted=false
        while(q.isNotEmpty()&&nodes.size<limit){
            val n=q.removeFirst()
            // Never read marked private content or its descendants. An unrelated hidden message preview
            // must not block a benign search/scroll in the ordinary toolbar or list.
            if(surface&&dataSensitive(n)){
                if(n==root||n.isPassword||n.isEditable)sensitive=true
                release(n);continue
            }
            nodes.add(n)
            if(n.isVisibleToUser){
                if(n.isPassword||dataSensitive(n))sensitive=true
                if(!dataSensitive(n)){
                    val label=(n.text?.toString().orEmpty()+" "+n.contentDescription?.toString().orEmpty()).trim()
                    if(label.length<=120&&Regex("(?i)^(enter (your )?(password|pin|passcode)|verify your identity|confirm (your )?password|payment details|enter verification code|enter security code|security verification)$").matches(label))sensitive=true
                }
            }
            if(surface&&!n.isVisibleToUser&&n!=root)continue
            val capacity=limit-nodes.size-q.size
            if(n.childCount>capacity)omitted=true
            for(i in 0 until minOf(n.childCount,capacity.coerceAtLeast(0)))n.getChild(i)?.let(q::add)
        }
        val truncated=omitted||nodes.size>=limit||q.isNotEmpty()
        while(q.isNotEmpty())release(q.removeFirst())
        return Inspection(nodes,sensitive,truncated)
    }
    private fun clickLabels(labels:Set<String>,onlyPackage:Set<String>?=null,allowProtectedPackage:Boolean=false,prefixes:Set<String> = emptySet()):String{
        if(!unlocked())return "Unlock the phone manually first."
        val root=activeRoot()?:return "No active screen is available."
        val pkg=root.packageName?.toString()
        if((onlyPackage!=null && pkg !in onlyPackage)||(!allowProtectedPackage&&protectedPackage(pkg))){release(root);return "This screen needs manual interaction."}
        val scope="$pkg:${root.windowId}"
        val view=inspect(root,true)
        try{
            if(view.privateScreen||view.truncated)return "Please use sensitive or complex screens manually."
            fun matches(value:CharSequence?):Boolean{
                val text=value?.toString()?.trim()?.lowercase(java.util.Locale.ROOT)?:return false
                return text in labels||prefixes.any{text.startsWith(it)}
            }
            val candidates=view.nodes.filter{it.isVisibleToUser&&it.isEnabled&&!it.isPassword&&!dataSensitive(it)&&(matches(it.text)||matches(it.contentDescription))}
            val actionable=ArrayList<AccessibilityNodeInfo>()
            val parents=ArrayList<AccessibilityNodeInfo>()
            try{
                for(node in candidates.take(12)){
                    var current:AccessibilityNodeInfo?=node
                    for(i in 0..5){
                        val choice=current?:break
                        if(choice.isPassword||dataSensitive(choice)||!choice.isVisibleToUser||!choice.isEnabled||choice.packageName?.toString()!=pkg)break
                        if(choice.isClickable||supports(choice,AccessibilityNodeInfo.ACTION_CLICK)){if(actionable.none{it==choice})actionable.add(choice);break}
                        current=choice.parent?.also(parents::add)
                    }
                }
                if(view.truncated||candidates.size>12)return "The screen is complex. Scroll to the control and try again."
                if(actionable.size>1)return "More than one matching control is visible. Use a more specific label."
                val action=actionable.singleOrNull()?:return "No unique matching button is visible."
                if(!unlocked() || windowScope()!=scope || !action.refresh() || dataSensitive(action) || action.isPassword || !action.isEnabled || !action.isVisibleToUser)return "The screen changed. Repeat your command."
                return if(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))"Control activated." else "Android did not accept the click."
            }finally{parents.forEach(::release)}
        }finally{view.nodes.forEach(::release)}
    }
    /** Local user-requested screen controls, not screenshots, arbitrary content or background surveillance. */
    fun screenSnapshot():ScreenSnapshot?{
        if(!AssistantPreferences(this).screenEnabled||!unlocked())return null
        val root=activeRoot()?:return null
        val pkg=root.packageName?.toString()
        if(protectedPackage(pkg)||pkg==packageName){release(root);return null}
        val scope="$pkg:${root.windowId}"
        val view=inspect(root,true)
        try{
            if(view.privateScreen||view.truncated)return null
            val labels=ScreenPolicy.labels(view.nodes.filter{it.isVisibleToUser&&it.isEnabled&&it.isClickable&&!it.isEditable&&!it.isPassword}
                .mapNotNull{node->(node.contentDescription?.toString()?.takeIf{it.isNotBlank()}?:node.text?.toString())})
            val name=runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg!!,0)).toString().take(80)}.getOrDefault("Current app")
            return ScreenSnapshot(scope,name,labels,SystemClock.elapsedRealtime())
        }finally{view.nodes.forEach(::release)}
    }
    /** Only launcher-visible, ordinary apps may be searched. No content is sent to the planner. */
    fun foregroundSearchPackage():String? {
        if(!unlocked())return null
        val pkg=packageNameOfWindow()?.takeUnless(::protectedPackage)?:return null
        val homes=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY)
        if(homes.any{it.activityInfo.packageName==pkg})return null
        return pkg.takeIf{packageManager.getLaunchIntentForPackage(it)!=null}
    }
    private enum class SearchState { ENTERED, READY, OPENED, FOCUSED, WAITING, BLOCKED, AMBIGUOUS, CHANGED }
    /** Only inspect nearby ordinary ancestors for toolbar/search semantics, never unrelated fields. */
    private fun ancestorMatches(n:AccessibilityNodeInfo,pkg:String,predicate:(AccessibilityNodeInfo)->Boolean):Boolean{
        var p=n.parent
        repeat(4){
            val node=p?:return false
            try {
                if(!ordinary(node,pkg))return false
                if(predicate(node))return true
                p=node.parent
            }finally{release(node)}
        }
        release(p)
        return false
    }
    private fun searchAffordance(n:AccessibilityNodeInfo,pkg:String,rootBounds:Rect):Boolean {
        if(!ordinary(n,pkg)||n.isEditable)return false
        val b=bounds(n)
        if(b.isEmpty||!Rect.intersects(b,rootBounds))return false
        val upper=b.top<=rootBounds.top+rootBounds.height()*.35f
        // Search bars and toolbar icons may be text/image children inside a clickable container.
        // Explicit resource IDs and descriptions are preferred; plain text is accepted only in the upper toolbar.
        val desc=n.contentDescription?.toString()
        val text=n.text?.toString()
        val id=n.viewIdResourceName
        val button=n.className?.toString()?.contains("Button",true)==true
        if(!upper&&!button&&!SearchSurfacePolicy.resourceId(id))return false
        val toolbar=upper&&(button||SearchSurfacePolicy.resourceId(id)||SearchSurfacePolicy.combinedSearchLabel(text)||SearchSurfacePolicy.label(desc)||
            ancestorMatches(n,pkg){SearchSurfacePolicy.toolbarContainer(it.viewIdResourceName,it.className?.toString())||SearchSurfacePolicy.searchContainer(it.viewIdResourceName,it.className?.toString(),it.contentDescription?.toString())})
        return SearchSurfacePolicy.affordance(id,text,desc,toolbar)
    }
    private fun inspectSearch(pkg:String,query:String?,allowOpen:Boolean,allowFocus:Boolean):SearchState {
        if(!unlocked()||protectedPackage(pkg)||current()!==this||!AssistantPreferences(this).screenEnabled)return SearchState.BLOCKED
        val root=activeRoot()?:return SearchState.WAITING
        if(root.packageName?.toString()!=pkg){release(root);return SearchState.CHANGED}
        val scope="$pkg:${root.windowId}"
        val rootBounds=bounds(root)
        val view=inspect(root,true)
        try {
            if(view.privateScreen)return SearchState.BLOCKED
            fun searchEditor(n:AccessibilityNodeInfo):Boolean {
                if(!ordinary(n,pkg)||!n.isEditable)return false
                val hint=if(n.isShowingHintText)n.text?.toString() else null
                if(SearchSurfacePolicy.editor(n.viewIdResourceName,n.hintText?.toString(),n.contentDescription?.toString(),hint))return true
                // Some search editors expose a generic EditText nested inside a semantic SearchView.
                // Inherit only a neighboring verified search container, not position or keyboard focus alone.
                return ancestorMatches(n,pkg){SearchSurfacePolicy.searchContainer(it.viewIdResourceName,it.className?.toString(),it.contentDescription?.toString())}&&
                    SearchSurfacePolicy.editor(n.viewIdResourceName,n.hintText?.toString(),n.contentDescription?.toString(),hint,true)
            }
            val candidates=view.nodes.filter(::searchEditor).distinct()
            if(candidates.size>1)return SearchState.AMBIGUOUS
            val editor=candidates.singleOrNull()
            if(editor!=null){
                if(view.truncated&&!editor.isFocused)return SearchState.AMBIGUOUS
                if(!unlocked()||windowScope()!=scope||!editor.refresh()||!searchEditor(editor))return SearchState.CHANGED
                if(query==null)return SearchState.READY
                val args=Bundle().apply{putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query)}
                if(editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))return SearchState.ENTERED
                if(allowFocus&&!editor.isFocused){
                    val accepted=editor.performAction(AccessibilityNodeInfo.ACTION_FOCUS)||
                        ((editor.isClickable||supports(editor,AccessibilityNodeInfo.ACTION_CLICK))&&editor.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                    if(accepted)return SearchState.FOCUSED
                }
                return SearchState.BLOCKED
            }
            if(!allowOpen)return SearchState.WAITING
            // Resolve a semantic search child to the nearest clickable ancestor, not a coordinate guess.
            val parents=ArrayList<AccessibilityNodeInfo>()
            val matches=ArrayList<Pair<AccessibilityNodeInfo,AccessibilityNodeInfo>>()
            try {
                val semantic=view.nodes.filter{searchAffordance(it,pkg,rootBounds)}.distinct()
                if(semantic.size>20)return SearchState.AMBIGUOUS
                for(child in semantic){
                    var node:AccessibilityNodeInfo?=child
                    for(depth in 0..4){
                        val currentNode=node?:break
                        if(!ordinary(currentNode,pkg)||currentNode.isEditable)break
                        val b=bounds(currentNode)
                        val cb=bounds(child)
                        // Do not turn a tiny icon into a click on a whole feed/list or full-screen ancestor.
                        if(b.isEmpty||!b.contains(cb)||b.height()>rootBounds.height()*.45f)break
                        if(currentNode.isClickable||supports(currentNode,AccessibilityNodeInfo.ACTION_CLICK)){
                            if(matches.none{it.second==currentNode})matches.add(child to currentNode)
                            break
                        }
                        node=currentNode.parent?.also(parents::add)
                    }
                }
                if(matches.isEmpty())return if(view.truncated)SearchState.AMBIGUOUS else SearchState.WAITING
                fun ancestorOf(ancestor:AccessibilityNodeInfo,descendant:AccessibilityNodeInfo):Boolean {
                    var n=descendant.parent?.also(parents::add)
                    repeat(4){val parent=n?:return false;if(parent==ancestor)return true;n=parent.parent?.also(parents::add)}
                    return false
                }
                val leaf=matches.filter{candidate->matches.none{other->other.second!=candidate.second&&ancestorOf(candidate.second,other.second)}}
                if(leaf.size!=1)return SearchState.AMBIGUOUS
                val (child,button)=leaf.single()
                if(matches.any{it.second!=button&&!ancestorOf(it.second,button)})return SearchState.AMBIGUOUS
                if(view.truncated&&!SearchSurfacePolicy.resourceId(child.viewIdResourceName)&&!SearchSurfacePolicy.label(child.contentDescription?.toString()))return SearchState.AMBIGUOUS
                if(!unlocked()||windowScope()!=scope||!child.refresh()||!searchAffordance(child,pkg,rootBounds)||!button.refresh()||!ordinary(button,pkg)||button.isEditable)return SearchState.CHANGED
                val cb=bounds(child);val bb=bounds(button)
                if(!bb.contains(cb)||bb.height()>rootBounds.height()*.45f||!(button.isClickable||supports(button,AccessibilityNodeInfo.ACTION_CLICK)))return SearchState.CHANGED
                return if(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))SearchState.OPENED else SearchState.BLOCKED
            }finally{parents.forEach(::release)}
        }finally{view.nodes.forEach(::release)}
    }
    /** Wait for the actual app window, not merely a successful launch intent. */
    suspend fun awaitApp(pkg:String,allowed:()->Boolean={true}):Boolean{
        repeat(24){
            if(!unlocked()||current()!==this||!allowed())return false
            if(packageNameOfWindow()==pkg)return true
            delay(250)
        }
        return false
    }
    fun activePackage():String?=packageNameOfWindow()
    /** Bounded search, including the keyboard window transition. Never click a result or submit a message. */
    suspend fun searchApp(app:String?,query:String?,boundPackage:String?,allowed:()->Boolean={true}):PhoneTools.Result {
        fun fail(msg:String)=PhoneTools.Result(msg,success=false)
        if(!AssistantPreferences(this).screenEnabled)return fail("Enable screen understanding in Jarvis Settings for in-app search.")
        if(!allowed()||!unlocked()||(query!=null&&!VoicePlanPolicy.validQuery(query)))return fail("Use an ordinary search query on your unlocked phone.")
        val pkg=if(app==null)boundPackage else PhoneTools.resolveAppPackage(this,app)
        if(pkg==null||protectedPackage(pkg))return fail("I couldn't identify a unique searchable app. Open it manually and try search here.")
        if(app==null&&foregroundSearchPackage()!=pkg)return fail("The active app changed. Repeat your search request.")
        val name=app?:runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString()}.getOrDefault("the current app")
        if(packageNameOfWindow()!=pkg){
            if(app==null||!PhoneTools.launchPackage(this,pkg))return fail("I couldn't open $name.")
            if(!awaitApp(pkg){allowed()&&AssistantPreferences(this).screenEnabled})return fail("$name did not open a searchable screen. Try again when it is visible.")
        }
        var opened=false
        var focused=false
        var changed=0
        repeat(24){
            if(!allowed()||!unlocked()||current()!==this||!AssistantPreferences(this).screenEnabled)return fail("Search stopped.")
            when(inspectSearch(pkg,query,!opened,!focused)){
                SearchState.ENTERED->return PhoneTools.Result("Entered your search in $name. Review the results.",external=true)
                SearchState.READY->return PhoneTools.Result("Opened search in $name. Say search here followed by your query.",external=true)
                SearchState.OPENED->{opened=true;changed=0}
                SearchState.FOCUSED->focused=true
                SearchState.BLOCKED->return fail("The search control is protected or Android did not accept the action. Use its search field manually.")
                SearchState.AMBIGUOUS->return fail("Multiple or complex search controls are visible. Say tap search, or open the search box and say search here.")
                SearchState.CHANGED->{if(++changed>=4)return fail("The active screen changed. Repeat your search request.")}
                SearchState.WAITING->Unit
            }
            delay(250)
        }
        return fail(if(opened)"Opened a search control in $name, but Android did not expose an editable search field. Try saying search here when it appears." else "No accessible search control found in $name. Say read screen or open the search manually.")
    }

    /** Explicit navigation label approved by the user, scoped to the verified app. */
    fun selectControl(label:String,expectedPackage:String?):String{
        if(expectedPackage==null||packageNameOfWindow()!=expectedPackage||!VoicePlanPolicy.validControl(label))return "That control or app is not available for voice navigation."
        if(!AssistantPreferences(this).screenEnabled)return "Enable screen understanding to select app controls."
        return clickLabels(setOf(label.trim().lowercase(java.util.Locale.ROOT)),setOf(expectedPackage))
    }
    fun tap(label:String):String{
        if(SystemCommands.protectedLabel(label))return "For security, interact with that control manually."
        return clickLabels(setOf(label.lowercase(java.util.Locale.ROOT)))
    }
    fun dictate(text:String):String{
        if(!unlocked())return "Unlock the phone manually first."
        if(SystemCommands.protectedDictation(text))return "Don't dictate passwords, codes or payment information."
        val root=activeRoot()?:return "No active editable field."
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
    suspend fun scroll(direction:SystemCommand.Direction,expectedPackage:String?=null):String{
        if(!unlocked()||protectedPackage(packageNameOfWindow()))return "Use this screen manually."
        val root=activeRoot()?:return "No active screen."
        val pkg=root.packageName?.toString()?:run{release(root);return "No active app."}
        if(expectedPackage!=null&&pkg!=expectedPackage){release(root);return "The active app changed. Repeat your command."}
        val scope="$pkg:${root.windowId}"
        val screenBounds=bounds(root)
        val view=inspect(root,true)
        val primary=when(direction){
            SystemCommand.Direction.DOWN->AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id
            SystemCommand.Direction.UP->AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id
            SystemCommand.Direction.LEFT->AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id
            SystemCommand.Direction.RIGHT->AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id
        }
        val secondary=when(direction){
            SystemCommand.Direction.DOWN->AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            SystemCommand.Direction.UP->AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else->null
        }
        var gestureAllowed=false
        try{
            if(view.privateScreen)return "Use this sensitive screen manually."
            // Prefer Android's semantic scroll action on the main visible scroll container. A large feed
            // can be partially scanned without trying to tap unknown controls.
            fun area(n:AccessibilityNodeInfo):Long {
                val b=bounds(n)
                if(!b.intersect(screenBounds))return 0
                return b.width().toLong()*b.height()
            }
            val candidates=view.nodes.filter{ordinary(it,pkg)&&it.isScrollable&&(supports(it,primary)||(secondary!=null&&supports(it,secondary)))&&area(it)>0}
                .distinct().sortedByDescending(::area)
            val node=candidates.firstOrNull()
            if(node!=null){
                if(!unlocked()||windowScope()!=scope||!node.refresh()||!ordinary(node,pkg)||!node.isScrollable)return "The active screen changed. Repeat your command."
                if(supports(node,primary)&&node.performAction(primary))return "Scrolled."
                if(secondary!=null&&supports(node,secondary)&&node.performAction(secondary))return "Scrolled."
            }
            // For WebView/custom UIs that omit scroll actions, a single bounded swipe is safe only
            // on a fully inspected ordinary window. No blind swipes on protected/complex screens.
            gestureAllowed=!view.truncated&&!screenBounds.isEmpty
        }finally{view.nodes.forEach(::release)}
        if(!gestureAllowed)return "No accessible scrolling control was found on this screen."
        if(!unlocked()||windowScope()!=scope)return "The active screen changed. Repeat your command."
        val w=screenBounds.width().toFloat();val h=screenBounds.height().toFloat()
        val x=screenBounds.left.toFloat();val y=screenBounds.top.toFloat()
        val path=Path()
        when(direction){
            SystemCommand.Direction.DOWN->{path.moveTo(x+w*.5f,y+h*.75f);path.lineTo(x+w*.5f,y+h*.33f)}
            SystemCommand.Direction.UP->{path.moveTo(x+w*.5f,y+h*.33f);path.lineTo(x+w*.5f,y+h*.75f)}
            SystemCommand.Direction.LEFT->{path.moveTo(x+w*.8f,y+h*.5f);path.lineTo(x+w*.2f,y+h*.5f)}
            SystemCommand.Direction.RIGHT->{path.moveTo(x+w*.2f,y+h*.5f);path.lineTo(x+w*.8f,y+h*.5f)}
        }
        val gesture=GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,390)).build()
        val done=withTimeoutOrNull(1500){suspendCancellableCoroutine<Boolean>{cont->
            val accepted=dispatchGesture(gesture,object:GestureResultCallback(){
                override fun onCompleted(gestureDescription:GestureDescription?){if(cont.isActive)cont.resume(true)}
                override fun onCancelled(gestureDescription:GestureDescription?){if(cont.isActive)cont.resume(false)}
            },null)
            if(!accepted&&cont.isActive)cont.resume(false)
        }}?:false
        return if(done)"Scroll gesture completed." else "Android did not complete that gesture."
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

