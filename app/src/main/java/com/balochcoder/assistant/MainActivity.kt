package com.balochcoder.assistant

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import com.balochcoder.assistant.data.AssistantPreferences
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.balochcoder.assistant.ui.AssistantApp

class MainActivity: ComponentActivity() {
    companion object {const val ACTION_VOICE="com.balochcoder.assistant.action.VOICE"}
    private var voiceRequest by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(intent.action==ACTION_VOICE||intent.action==Intent.ACTION_ASSIST)voiceRequest++
        applyScreenPrivacy(AssistantPreferences(this).screenPrivacy)
        if(Build.VERSION.SDK_INT>=31)window.setHideOverlayWindows(true)
        enableEdgeToEdge()
        setContent { AssistantApp(voiceRequest=voiceRequest) }
    }
    fun applyScreenPrivacy(enabled:Boolean){
        if(enabled)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        if(intent.action==ACTION_VOICE||intent.action==Intent.ACTION_ASSIST)voiceRequest++
    }
}
