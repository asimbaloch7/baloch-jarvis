package com.balochcoder.assistant.platform

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NotificationGroup(val app: String,val count: Int,val important: Int)
class NotificationMonitor : NotificationListenerService() {
    companion object {
        private val internal=MutableStateFlow<List<NotificationGroup>>(emptyList())
        val groups: StateFlow<List<NotificationGroup>> = internal
        fun permitted(context: Context)=context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context,NotificationMonitor::class.java))
    }
    private val handler=Handler(Looper.getMainLooper())
    private var linked=false
    private var queued=false
    private val refresh=Runnable { queued=false;if(linked && permitted(this)) update() else internal.value=emptyList() }
    private fun schedule(){if(!linked||queued)return;queued=true;handler.postDelayed(refresh,250)}
    override fun onListenerConnected() { linked=true;schedule() }
    override fun onListenerDisconnected() { linked=false;queued=false;handler.removeCallbacks(refresh);internal.value=emptyList() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { schedule() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { schedule() }
    override fun onDestroy(){linked=false;queued=false;handler.removeCallbacks(refresh);internal.value=emptyList();super.onDestroy()}
    private fun update() {
        // Metadata only: do not read message bodies, titles, OTPs, or store notification contents.
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
            .filter { it.packageName!=packageName && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
        internal.value=list.groupBy{it.packageName}.map { (pkg,items) ->
            val label=runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString() }.getOrDefault(pkg)
            NotificationGroup(label,items.size,items.count { it.notification.category in setOf(Notification.CATEGORY_CALL,Notification.CATEGORY_MESSAGE,Notification.CATEGORY_EVENT,Notification.CATEGORY_REMINDER) })
        }.sortedWith(compareByDescending<NotificationGroup>{it.important}.thenByDescending{it.count})
    }
}
