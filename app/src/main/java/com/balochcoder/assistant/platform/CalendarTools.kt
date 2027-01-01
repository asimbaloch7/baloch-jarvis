package com.balochcoder.assistant.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.ContentUris
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.balochcoder.assistant.domain.CalendarDraft
import java.time.ZonedDateTime
import com.balochcoder.assistant.domain.Dates

data class AgendaEvent(val title:String,val start:Long,val end:Long,val allDay:Boolean)
object CalendarTools{
    fun permitted(ctx:Context)=ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED
    /** Only today's instances; no calendar write permission or attendee collection. IO only. */
    fun today(ctx:Context,now:ZonedDateTime=ZonedDateTime.now()):List<AgendaEvent>{
        check(permitted(ctx)){"Allow optional calendar read access first."}
        val start=now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
        val end=now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val uri=CalendarContract.Instances.CONTENT_URI.buildUpon().also{ContentUris.appendId(it,start);ContentUris.appendId(it,end-1)}.build()
        return ctx.contentResolver.query(uri,arrayOf(CalendarContract.Instances.TITLE,CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,CalendarContract.Instances.ALL_DAY),"${CalendarContract.Instances.VISIBLE}=?",arrayOf("1"),"${CalendarContract.Instances.BEGIN} ASC")?.use{c->
            buildList{while(size<30&&c.moveToNext())add(AgendaEvent(c.getString(0)?.take(160)?:"Untitled event",c.getLong(1),c.getLong(2),c.getInt(3)==1))}
        }?:emptyList()
    }
    fun summary(rows:List<AgendaEvent>)=if(rows.isEmpty())"No events in your visible calendars today." else rows.joinToString("\n"){(if(it.allDay)"All day" else Dates.label(it.start))+" — "+it.title}
    fun draft(ctx:Context,draft:CalendarDraft):String{
        if(draft.start<=System.currentTimeMillis())return "Choose a future event time."
        return try{
            ctx.startActivity(Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE,draft.title)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,draft.start)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,draft.end)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Calendar editor opened. Review and save the event there."
        }catch(_:Exception){"No compatible calendar editor is available."}
    }
}
