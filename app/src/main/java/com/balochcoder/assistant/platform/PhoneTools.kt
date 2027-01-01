package com.balochcoder.assistant.platform

import android.content.*
import android.app.KeyguardManager
import android.os.PowerManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.R
import com.balochcoder.assistant.domain.DeviceCommand

object PhoneTools {
    fun unlocked(context:Context):Boolean {
        val keys=context.getSystemService(KeyguardManager::class.java)
        return !keys.isKeyguardLocked&&!keys.isDeviceLocked&&context.getSystemService(PowerManager::class.java).isInteractive
    }
    val systemNames = listOf("Settings","Wi-Fi","Bluetooth","Display","Camera","Calculator","Calendar","Google","YouTube","Browser","GitHub","Baloch Coder","Phone","Maps","Gallery","Clock")
    data class Result(val message:String,val external:Boolean=false,val success:Boolean=true)
    fun installedNames(context: Context): List<String> = context.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
        .map { it.loadLabel(context.packageManager).toString() }.distinct().sortedBy { it.lowercase() }
    private fun open(context:Context,intent:Intent):Boolean=try{context.startActivity(intent);true}catch(_:ActivityNotFoundException){false}catch(_:SecurityException){false}
    fun launch(context: Context, name: String): Boolean {
        if(!unlocked(context))return false
        val target = name.trim().lowercase()
        val intent = when(target) {
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            "wifi","wi-fi","wireless","wifi settings" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth","bluetooth settings" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "mobile data","data","internet" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "airplane mode" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "location","gps" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "do not disturb" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "display","brightness","display settings" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound","volume","sound settings" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "camera","back camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "calculator" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
            "calendar" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            "clock","alarm" -> Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
            "phone","dialer" -> Intent(Intent.ACTION_DIAL)
            "gallery","photos" -> installedIntent(context, "Gallery") ?: Intent(Intent.ACTION_VIEW).setType("image/*")
            "github" -> Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com"))
            "baloch coder","balochcoder" -> Intent(Intent.ACTION_VIEW,Uri.parse("https://balochcoder.com"))
            "browser","google" -> Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com"))
            "youtube" -> installedIntent(context,"YouTube") ?: Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com"))
            "maps","google maps" -> installedIntent(context,"Maps") ?: Intent(Intent.ACTION_VIEW,Uri.parse("https://maps.google.com"))
            else -> installedIntent(context,name)
        } ?: return false
        return open(context,intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    /** Resolve launcher labels uniquely; never choose between work/personal or similarly named apps. */
    fun resolveAppPackage(context:Context,name:String):String? {
        val target=name.trim().lowercase(java.util.Locale.ROOT)
        val aliases=mapOf("whats app" to "whatsapp","whatsapp messenger" to "whatsapp","you tube" to "youtube",
            "google chrome" to "chrome","samsung internet" to "internet")
        val label=aliases[target]?:target
        val matches=context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),PackageManager.MATCH_ALL)
            .filter{it.loadLabel(context.packageManager).toString().trim().lowercase(java.util.Locale.ROOT)==label}
            .map{it.activityInfo.packageName}.distinct()
        return matches.singleOrNull()
    }
    private fun installedIntent(context:Context,name:String):Intent? =
        resolveAppPackage(context,name)?.let{context.packageManager.getLaunchIntentForPackage(it)}
    fun launchPackage(context:Context,pkg:String):Boolean {
        if(!unlocked(context))return false
        val intent=context.packageManager.getLaunchIntentForPackage(pkg)?:return false
        return open(context,intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun execute(context:Context,command:DeviceCommand):Result {
        if(!unlocked(context))return Result("Unlock your phone manually first.",success=false)
        return when(command){
        is DeviceCommand.Open -> if(launch(context,command.app))Result("Opening ${command.app}.",true) else Result("I couldn't open ${command.app}. Try the exact installed app name.",success=false)
        is DeviceCommand.Settings -> if(launch(context,command.section))Result(if(command.section.equals("do not disturb",true))"Opening sound settings. Adjust Do not disturb yourself." else "Opening ${command.section} settings. Android requires you to change this setting yourself.",true) else Result("That setting isn't available on this phone.",success=false)
        is DeviceCommand.Search -> {
            val uri=when(command.engine){
                DeviceCommand.Engine.GOOGLE -> Uri.Builder().scheme("https").authority("www.google.com").path("/search").appendQueryParameter("q",command.query).build()
                DeviceCommand.Engine.YOUTUBE -> Uri.Builder().scheme("https").authority("www.youtube.com").path("/results").appendQueryParameter("search_query",command.query).build()
                DeviceCommand.Engine.MAPS -> Uri.Builder().scheme("https").authority("www.google.com").path("/maps/search/").appendQueryParameter("api","1").appendQueryParameter("query",command.query).build()
            }
            if(open(context,Intent(Intent.ACTION_VIEW,uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))Result("Searching for ${command.query}.",true) else Result("No browser or compatible app is available.",success=false)
        }
        is DeviceCommand.Dial -> if(open(context,Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",command.number,null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))Result("Number opened in the dialer. Tap Call yourself.",true) else Result("Dialer unavailable.",success=false)
        is DeviceCommand.Volume -> try {
            val audio=context.getSystemService(AudioManager::class.java); val stream=AudioManager.STREAM_MUSIC
            when(command.mode){
                DeviceCommand.VolumeMode.SET->audio.setStreamVolume(stream,(audio.getStreamMaxVolume(stream)*(command.percent?:0)/100.0).toInt(),AudioManager.FLAG_SHOW_UI)
                DeviceCommand.VolumeMode.UP->audio.adjustStreamVolume(stream,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI)
                DeviceCommand.VolumeMode.DOWN->audio.adjustStreamVolume(stream,AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI)
                DeviceCommand.VolumeMode.MUTE->audio.adjustStreamVolume(stream,AudioManager.ADJUST_MUTE,AudioManager.FLAG_SHOW_UI)
                DeviceCommand.VolumeMode.UNMUTE->audio.adjustStreamVolume(stream,AudioManager.ADJUST_UNMUTE,AudioManager.FLAG_SHOW_UI)
            };Result("Media volume adjusted.")
        }catch(_:Exception){Result("Android couldn't change the media volume.",success=false)}
        is DeviceCommand.Torch -> try {
            val camera=context.getSystemService(CameraManager::class.java)
            val id=camera.cameraIdList.firstOrNull{ camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)==true }
            if(id==null)Result("No flashlight was found.",success=false) else { camera.setTorchMode(id,command.enabled);Result(if(command.enabled)"Flashlight on." else "Flashlight off.") }
        }catch(_:SecurityException){Result("Allow Camera permission in Android app settings to control the flashlight.",success=false)}catch(_:Exception){Result("The flashlight is busy or unavailable.",success=false)}
    }
    }
    fun pinVoiceShortcut(context:Context):Boolean=try{
        val manager=context.getSystemService(ShortcutManager::class.java)
        if(!manager.isRequestPinShortcutSupported)false else manager.requestPinShortcut(ShortcutInfo.Builder(context,"baloch-voice-v1")
            .setShortLabel("Voice agent").setLongLabel("Baloch Assistant voice conversation")
            .setIcon(Icon.createWithResource(context,R.drawable.ic_voice_shortcut))
            .setIntent(Intent(context,MainActivity::class.java).setAction(MainActivity.ACTION_VOICE)).build(),null)
    }catch(_:Exception){false}
    fun share(context: Context,text: String){
        open(context,Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Share draft").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
