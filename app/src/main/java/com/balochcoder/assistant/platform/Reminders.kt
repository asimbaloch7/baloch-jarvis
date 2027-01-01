package com.balochcoder.assistant.platform

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.R
import com.balochcoder.assistant.data.Store
import com.balochcoder.assistant.domain.Entry
import com.balochcoder.assistant.domain.Kind
import kotlin.concurrent.thread

class Reminders(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private fun pending(id: Long): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setData(Uri.parse("baloch-assistant://reminder/$id")).putExtra("id",id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun schedule(entry: Entry) {
        if(entry.kind != Kind.REMINDER || entry.done || entry.due == null) return
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,maxOf(entry.due, System.currentTimeMillis()+1000),pending(entry.id))
    }
    fun cancel(id: Long) { alarms.cancel(pending(id));context.getSystemService(NotificationManager::class.java).cancel(id.toString(),1) }
    companion object {
        const val CHANNEL = "planner_reminders"
        fun setup(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL,"Planner reminders",NotificationManager.IMPORTANCE_HIGH))
        }
    }
}
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        val id=intent.getLongExtra("id",-1); if(id<0) return
        val go=goAsync()
        thread {
            try {
                val entry=Store(context).use { it.get(id) } ?: return@thread
                if(entry.done || entry.kind!=Kind.REMINDER || entry.due==null) return@thread
                if(entry.due>System.currentTimeMillis()){Reminders(context).schedule(entry);return@thread}
                if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return@thread
                Reminders.setup(context)
                val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification=Notification.Builder(context,Reminders.CHANNEL).setSmallIcon(R.drawable.ic_orbit)
                    .setContentTitle("Planner reminder").setContentText(entry.title).setStyle(Notification.BigTextStyle().bigText(entry.title))
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build()
                context.getSystemService(NotificationManager::class.java).notify(id.toString(),1,notification)
            } catch(_:Exception){ /* Storage/permission failure: fail closed without disclosing data. */ } finally { go.finish() }
        }
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        if(intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val go=goAsync()
        thread {
            try { Store(context).use { store -> store.pendingReminders().forEach { runCatching{Reminders(context).schedule(it)} } } }
            catch(_:Exception){ /* No destructive recovery. */ } finally { go.finish() }
        }
    }
}
