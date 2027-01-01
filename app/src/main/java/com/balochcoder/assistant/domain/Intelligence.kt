package com.balochcoder.assistant.domain

import java.time.*
import java.util.Locale

/** Deterministic retrieval. No embeddings service, no private data leaving the device. */
object MemorySearch {
    private val words = Regex("[\\p{L}\\p{N}]+")
    private val stop = setOf("the","a","an","and","or","to","for","in","of","on","is","it","my","me","i","what","about","tell","please","recall","with","memory","do","how","can","you")
    private fun tokens(text:String)=words.findAll(text.lowercase(Locale.ROOT).take(12000)).map{it.value}.filter{it.length>=2&&it !in stop}.take(256).toSet()
    fun rank(entries:List<Entry>, query:String, limit:Int=5):List<Entry>{
        val candidates=entries.asSequence().filter{it.kind==Kind.MEMORY}
        val q=tokens(query)
        if(query.isBlank())return candidates.sortedByDescending{it.created}.take(limit.coerceIn(1,15)).toList()
        if(q.isEmpty())return emptyList()
        val phrase=query.trim().lowercase(Locale.ROOT)
        val best=compareByDescending<Pair<Entry,Int>>{it.second}.thenByDescending{it.first.created}.thenByDescending{it.first.id}
        val max=limit.coerceIn(1,15)
        val top=java.util.PriorityQueue<Pair<Entry,Int>>(max,best.reversed())
        for(e in candidates){
            val title=tokens(e.title);val body=tokens(e.body)
            val matched=q.count{it in title||it in body}
            if(matched==0)continue
            val exact=if(phrase.length>=3&&(e.title.lowercase(Locale.ROOT).contains(phrase)||e.body.lowercase(Locale.ROOT).contains(phrase)))5 else 0
            val scored=e to (matched*4+q.count{it in title}*3+exact)
            if(top.size<max)top.add(scored) else if(best.compare(scored,top.peek())<0){top.poll();top.add(scored)}
        }
        return top.sortedWith(best).map{it.first}
    }
    fun summary(rows:List<Entry>)=if(rows.isEmpty())"No matching saved memories." else rows.joinToString("\n\n"){it.title+(if(it.body.isNotBlank()&&it.body!=it.title)"\n"+it.body.take(1000) else "")}
    fun cloudContext(rows:List<Entry>)=rows.take(3).filterNot{SystemCommands.protectedDictation(it.title+" "+it.body)}
        .joinToString("\n"){("- "+it.title+" — "+it.body).take(700)}
}

data class DailyBrief(val overdue:Int,val dueToday:Int,val unscheduled:Int,val future:Int,val priorities:List<Entry>){
    fun summary():String=buildString{
        append("Daily plan: $overdue overdue, $dueToday due today, $unscheduled unscheduled.")
        if(priorities.isNotEmpty())append("\nTop priorities:\n"+priorities.mapIndexed{i,e->"${i+1}. ${e.title}"+(e.due?.let{" · "+Dates.label(it)}?:"")}.joinToString("\n"))
        else append("\nNo pending tasks due today.")
        append("\nSuggested learning blocks: Web development 3h 30m, Python DSA 1h 30m. Adjust around your commitments.")
    }
}
object DailyPlanner{
    fun build(entries:List<Entry>,now:ZonedDateTime=ZonedDateTime.now()):DailyBrief{
        val current=now.toInstant().toEpochMilli()
        val end=now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val pending=entries.filter{!it.done&&it.kind in setOf(Kind.TASK,Kind.REMINDER,Kind.FOLLOW_UP)}
        fun group(e:Entry)=when{e.due==null->2;e.due<current->0;e.due<end->1;else->3}
        val counts=pending.groupingBy(::group).eachCount()
        val top=pending.filter{group(it)<3}.sortedWith(compareBy<Entry>{group(it)}.thenBy{it.due?:Long.MAX_VALUE}.thenBy{it.created}.thenBy{it.id}).take(3)
        return DailyBrief(counts[0]?:0,counts[1]?:0,counts[2]?:0,counts[3]?:0,top)
    }
    fun nextDaily(hour:Int,minute:Int,now:ZonedDateTime=ZonedDateTime.now()):Long{
        require(hour in 0..23&&minute in 0..59)
        var next=now.toLocalDate().atTime(hour,minute).atZone(now.zone)
        if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(hour,minute).atZone(now.zone)
        return next.toInstant().toEpochMilli()
    }
}

data class BusyInterval(val start:Long,val end:Long)
data class FocusBlock(val subject:String,val start:Long,val end:Long)
data class FocusPlan(val blocks:List<FocusBlock>,val remainingMinutes:Int)

/** Merge overlapping events, then greedily allocate bounded study windows without editing the calendar. */
object FocusPlanner{
    fun plan(now:ZonedDateTime,busy:List<BusyInterval>):FocusPlan{
        // Use 08:00–22:00 local time, rounded up to the next 15-minute boundary.
        val minute=60_000L
        val start=maxOf(now.toLocalDate().atTime(8,0).atZone(now.zone).toInstant().toEpochMilli(),
            ((now.toInstant().toEpochMilli()+15*minute-1)/(15*minute))*(15*minute))
        val end=now.toLocalDate().atTime(22,0).atZone(now.zone).toInstant().toEpochMilli()
        if(start>=end)return FocusPlan(emptyList(),300)
        val merged=mutableListOf<BusyInterval>()
        busy.filter{it.end>it.start&&it.start<end&&it.end>start}.sortedBy{it.start}.forEach{b->
            val clipped=BusyInterval(maxOf(start,b.start),minOf(end,b.end))
            val last=merged.lastOrNull()
            if(last!=null&&clipped.start<=last.end)merged[merged.lastIndex]=BusyInterval(last.start,maxOf(last.end,clipped.end))
            else merged.add(clipped)
        }
        val blocks=mutableListOf<FocusBlock>()
        val remaining=intArrayOf(210,90)
        val subjects=listOf("Web development","Python DSA")
        fun fill(a:Long,b:Long){
            var cursor=a
            while(b-cursor>=minute&&remaining.sum()>0){
                val i=if(remaining[0]>0)0 else 1
                val length=minOf(remaining[i],60,((b-cursor)/minute).toInt())
                if(length<15&&length<remaining[i])break
                val stop=cursor+length*minute
                blocks.add(FocusBlock(subjects[i],cursor,stop))
                remaining[i]-=length
                cursor=stop+5*minute
            }
        }
        var cursor=start
        merged.forEach{b->fill(cursor,b.start);cursor=maxOf(cursor,b.end)}
        fill(cursor,end)
        return FocusPlan(blocks,remaining.sum())
    }
}
data class RepoRef(val owner:String,val name:String){
    val slug get()="$owner/$name"
    val url get()="https://github.com/$slug"
    companion object{
        private val owner=Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})")
        private val repo=Regex("[A-Za-z0-9_.-]{1,100}")
        fun parse(raw:String):RepoRef?{
            val parts=raw.trim().removePrefix("https://github.com/").trimEnd('/').split('/')
            if(parts.size!=2||!owner.matches(parts[0])||!repo.matches(parts[1])||parts[1] in setOf(".",".."))return null
            return RepoRef(parts[0],parts[1].removeSuffix(".git")).takeIf{it.name.isNotBlank()&&it.name !in setOf(".","..")}
        }
    }
}
data class CalendarDraft(val title:String,val start:Long,val durationMinutes:Int){
    val end get()=start+durationMinutes*60_000L
    companion object{
        fun parse(raw:String, now:ZonedDateTime=ZonedDateTime.now()):CalendarDraft?{
            val m=Regex("(?i)^calendar event (.+?) (today|tomorrow) at (\\d{1,2}:\\d{2}(?:\\s*(?:am|pm))?)(?: for (\\d{1,3}) minutes?)?$").matchEntire(raw.trim())?:return null
            val title=m.groupValues[1].trim()
            if(title.length !in 1..160)return null
            val start=Dates.parseTime(m.groupValues[2]+" "+m.groupValues[3],now)?:return null
            val duration=m.groupValues[4].ifBlank{"30"}.toIntOrNull()?:return null
            return CalendarDraft(title,start,duration).takeIf{duration in 5..480}
        }
    }
}

/** Screen inspection exposes only unique accessible labels, never arbitrary text fields. */
object ScreenPolicy{
    private val sensitive=Regex("(?i)\\b(otp|password|passcode|pin|verification|credential|security|payment|bank|wallet|card|account number|sign in|log in|allow|permission|authorize|purchase|checkout|transfer|install|uninstall|token|secret|recovery|private key|api key)\\b")
    private val secretLike=Regex("(?i)(?:\\b\\d{4,}\\b|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|https?://|[0-9a-f]{24,})")
    fun safeLabel(value:String):Boolean=value.length in 1..60&&!sensitive.containsMatchIn(value)&&!secretLike.containsMatchIn(value)&&!SystemCommands.protectedLabel(value)&&value.none{it.isISOControl()}
    fun labels(values:List<String>):List<String>{
        val sorted=values.map{it.trim()}.filter(::safeLabel)
        val counts=sorted.groupingBy{it.lowercase(Locale.ROOT)}.eachCount()
        return sorted.filter{counts[it.lowercase(Locale.ROOT)]==1}.take(12)
    }
    fun option(raw:String):Int?=Regex("(?i)^(?:tap|choose|select) option (\\d{1,2})$").matchEntire(raw.trim())?.groupValues?.get(1)?.toIntOrNull()?.takeIf{it in 1..12}
}
data class ScreenSnapshot(val scope:String,val app:String,val labels:List<String>,val at:Long){
    fun selected(index:Int,now:Long,current:ScreenSnapshot):String? =
        labels.getOrNull(index-1)?.takeIf{now-at in 0..60_000 && scope==current.scope && labels==current.labels&&ScreenPolicy.safeLabel(it)}
}
object ChatRetention{
    const val MAX_MESSAGES=100
    const val MAX_TEXT=12000
    fun bound(rows:List<Message>)=rows.takeLast(MAX_MESSAGES).map{it.copy(text=it.text.take(MAX_TEXT))}
}
