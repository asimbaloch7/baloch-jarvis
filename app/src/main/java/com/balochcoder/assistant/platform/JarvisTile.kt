package com.balochcoder.assistant.platform
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.balochcoder.assistant.MainActivity

/** Shortcut does not activate microphone on its own; it opens the visible voice mode chooser. */
class JarvisTile:TileService(){
    override fun onStartListening(){
        super.onStartListening()
        qsTile?.apply{state=if(JarvisVoiceService.status.value.active)Tile.STATE_ACTIVE else Tile.STATE_INACTIVE;label="Jarvis voice";updateTile()}
    }
    override fun onClick(){
        super.onClick()
        if(JarvisVoiceService.status.value.active){JarvisVoiceService.stop(this);onStartListening();return}
        val intent=Intent(this,MainActivity::class.java).setAction(MainActivity.ACTION_VOICE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        unlockAndRun{
            if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,7042,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}
