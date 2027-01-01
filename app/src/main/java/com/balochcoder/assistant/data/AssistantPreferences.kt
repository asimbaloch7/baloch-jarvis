package com.balochcoder.assistant.data

import android.content.Context

class AssistantPreferences(context:Context){
    private val p=context.applicationContext.getSharedPreferences("assistant_settings_v1",Context.MODE_PRIVATE)
    // Explicit opt-in after this upgrade; disabling never deletes the key.
    var cloudEnabled:Boolean
        get()=p.getBoolean("cloud_enabled",false)
        set(value){check(p.edit().putBoolean("cloud_enabled",value).commit())}
    var voiceCloudEnabled:Boolean
        get()=p.getBoolean("dynamic_voice_cloud",false)
        set(value){check(p.edit().putBoolean("dynamic_voice_cloud",value).commit())}
    var screenPrivacy:Boolean
        get()=p.getBoolean("screen_privacy",true)
        set(value){p.edit().putBoolean("screen_privacy",value).apply()}
    var saveHistory:Boolean
        get()=p.getBoolean("save_history",true)
        set(value){p.edit().putBoolean("save_history",value).apply()}
    var screenEnabled:Boolean
        get()=p.getBoolean("screen_controls",false)
        set(value){p.edit().putBoolean("screen_controls",value).apply()}
    var briefingEnabled:Boolean
        get()=p.getBoolean("daily_brief",false)
        set(value){p.edit().putBoolean("daily_brief",value).apply()}
    var briefingMinutes:Int
        get()=p.getInt("brief_minutes",8*60).coerceIn(0,1439)
        set(value){p.edit().putInt("brief_minutes",value.coerceIn(0,1439)).apply()}
    var model:String
        get()=p.getString("gemini_model","gemini-3.5-flash-lite")?:"gemini-3.5-flash-lite"
        set(value){if(value.matches(Regex("[A-Za-z0-9._-]{1,100}")))p.edit().putString("gemini_model",value).apply()}
    var repo:String
        get()=p.getString("developer_repo","asimbaloch7/bsc-elibrary").orEmpty()
        set(value){p.edit().putString("developer_repo",value).apply()}
}
