package com.balochcoder.assistant.platform

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import com.balochcoder.assistant.MainActivity
import com.balochcoder.assistant.R
import com.balochcoder.assistant.data.AssistantPreferences
import com.balochcoder.assistant.data.Store
import com.balochcoder.assistant.domain.DailyPlanner

object DailyBriefing{
    private const val CHANNEL="daily_briefing"
    private fun pending(ctx:Context)=PendingIntent.getBroadcast(ctx,7040,Intent(ctx,BriefingReceiver::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun reschedule(ctx:Context){
        val p=AssistantPreferences(ctx);val alarms=ctx.getSystemService(AlarmManager::class.java)
        alarms.cancel(pending(ctx))
        if(p.briefingEnabled){
            val mins=p.briefingMinutes
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,DailyPlanner.nextDaily(mins/60,mins%60),pending(ctx))
        }
    }
    fun notify(ctx:Context){
        if(!AssistantPreferences(ctx).briefingEnabled)return
        if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val stats=Store(ctx).use{DailyPlanner.build(it.all())}
        val nm=ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,"Daily planning briefing",NotificationManager.IMPORTANCE_DEFAULT))
        val open=PendingIntent.getActivity(ctx,7041,Intent(ctx,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(7040,Notification.Builder(ctx,CHANNEL).setSmallIcon(R.drawable.ic_orbit).setContentTitle("Your Jarvis daily briefing")
            .setContentText("${stats.overdue} overdue · ${stats.dueToday} due today · ${stats.unscheduled} unscheduled")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build())
    }
}
class BriefingReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val token=goAsync()
        kotlin.concurrent.thread{
            try{runCatching{DailyBriefing.reschedule(context)};if(intent.action==null)runCatching{DailyBriefing.notify(context)}}
            finally{token.finish()}
        }
    }
}
