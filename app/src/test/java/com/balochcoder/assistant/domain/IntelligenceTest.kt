package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class IntelligenceTest {
    private val now=ZonedDateTime.of(2027,1,1,9,0,0,0,ZoneId.of("Asia/Karachi"))
    private val ms=now.toInstant().toEpochMilli()
    private fun memory(id:Long,title:String,body:String="",created:Long=id)=Entry(id,Kind.MEMORY,title,body,created=created)
    @Test fun ranksRelevantTitleAboveBodyAndIgnoresNonMemory(){
        val rows=listOf(memory(1,"Kotlin coroutines","Flow"),memory(2,"Other notes","Kotlin coroutines"),Entry(3,Kind.TASK,"Kotlin coroutines"))
        assertEquals(listOf(1L,2L),MemorySearch.rank(rows,"Kotlin coroutines").map{it.id})
    }
    @Test fun irrelevantAndStopWordOnlyQueryReturnsNothing(){
        val rows=listOf(memory(1,"Kotlin"))
        assertTrue(MemorySearch.rank(rows,"JavaScript").isEmpty())
        assertTrue(MemorySearch.rank(rows,"what is it").isEmpty())
    }
    @Test fun memoryRankingUsesRecentOnTie(){
        val rows=listOf(memory(1,"Python",created=2),memory(9,"Python",created=1))
        assertEquals(listOf(1L,9L),MemorySearch.rank(rows,"python").map{it.id})
    }
    @Test fun cloudContextBoundedAndExcludesKnownSecrets(){
        val rows=listOf(memory(1,"API key","test"),memory(2,"Python","A".repeat(3000)),memory(3,"Other","B"),memory(4,"Fourth","C"))
        val context=MemorySearch.cloudContext(rows)
        assertFalse(context.contains("API key"));assertFalse(context.contains("Fourth"));assertTrue(context.length<2200)
    }
    @Test fun plannerSortsOverdueThenDueTodayThenUnscheduled(){
        val rows=listOf(Entry(1,Kind.TASK,"Later",due=ms+86_400_000),Entry(2,Kind.TASK,"Now",due=ms+3600_000),
            Entry(3,Kind.REMINDER,"Overdue",due=ms-3600_000),Entry(4,Kind.TASK,"Unscheduled"),Entry(5,Kind.TASK,"Done",done=true),Entry(6,Kind.MEMORY,"Memory"))
        val brief=DailyPlanner.build(rows,now)
        assertEquals(listOf(3L,2L,4L),brief.priorities.map{it.id})
        assertEquals(listOf(1,1,1,1),listOf(brief.overdue,brief.dueToday,brief.unscheduled,brief.future))
    }
    @Test fun plannerHandlesNoEntriesAndMidnightBoundary(){
        val tomorrow=now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        assertEquals(1,DailyPlanner.build(listOf(Entry(1,Kind.TASK,"Tomorrow",due=tomorrow)),now).future)
        assertTrue(DailyPlanner.build(emptyList(),now).priorities.isEmpty())
    }
    @Test fun dailyBriefSchedulesNextOccurrenceInLocalZone(){
        assertEquals(now.plusDays(1).withHour(8).toInstant().toEpochMilli(),DailyPlanner.nextDaily(8,0,now))
        assertEquals(now.withHour(10).toInstant().toEpochMilli(),DailyPlanner.nextDaily(10,0,now))
        assertEquals(now.plusDays(1).toInstant().toEpochMilli(),DailyPlanner.nextDaily(9,0,now))
    }
    @Test fun validRepoAndCanonicalUrl(){
        val repo=RepoRef.parse("https://github.com/asimbaloch7/dialysis-desk.git")
        assertEquals(RepoRef("asimbaloch7","dialysis-desk"),repo)
        assertEquals("https://github.com/asimbaloch7/dialysis-desk",repo?.url)
    }
    @Test fun rejectsRepoUrlInjectionAndPaths(){
        listOf("https://other.example/user/repo","user/repo?x=1","user/../repo","user/%2e%2e","u/repo#frag","user/..","user/.git","user/a/b","https://github.com@evil.com/u/r").forEach{assertNull(it,RepoRef.parse(it))}
    }
    @Test fun calendarDraftBoundsAndFuture(){
        val draft=CalendarDraft.parse("calendar event Kotlin study tomorrow at 10:00 for 45 minutes",now)
        assertEquals("Kotlin study",draft?.title);assertEquals(45,draft?.durationMinutes)
        assertEquals(now.plusDays(1).withHour(10).toInstant().toEpochMilli(),draft?.start)
        assertEquals(draft!!.start+45*60_000L,draft.end)
        assertNull(CalendarDraft.parse("calendar event Study today at 08:00",now))
        assertNull(CalendarDraft.parse("calendar event Study tomorrow at 10:00 for 999 minutes",now))
    }
    @Test fun taskDeadlineIsAllowedAndPastDeadlineRejected(){
        assertNull(PlanPolicy.validate(Plan(Tool.TASK,"Ship",due=ms+1000),ms))
        assertNotNull(PlanPolicy.validate(Plan(Tool.FOLLOW_UP,"Client","Draft",due=ms-1),ms))
        assertNotNull(PlanPolicy.validate(Plan(Tool.MEMORY,"Note",due=ms+1000),ms))
    }
    @Test fun screenLabelsRemoveSecretsDuplicatesAndLongStrings(){
        val rows=ScreenPolicy.labels(listOf("Search","Search","Open camera","Enter PIN","123456","test@example.com","A".repeat(61),"Calendar","Allow access"))
        assertEquals(listOf("Open camera","Calendar"),rows)
    }
    @Test fun contextSelectionMustMatchFreshScreenAndExpire(){
        val past=ScreenSnapshot("pkg:1","App",listOf("Search","Menu"),100)
        assertEquals("Menu",past.selected(2,110,past))
        assertNull(past.selected(2,61_000,past))
        assertNull(past.selected(2,110,past.copy(scope="pkg:2")))
        assertNull(past.selected(2,110,past.copy(labels=listOf("Menu","Search"))))
        assertNull(past.selected(3,110,past))
    }
    @Test fun screenCommandParsingIsExact(){
        assertEquals(2,ScreenPolicy.option("tap option 2"))
        assertNull(ScreenPolicy.option("tap option 13"));assertNull(ScreenPolicy.option("tap option 2 then send"))
    }
    @Test fun chatDataIsCappedWithoutReordering(){
        val rows=(1..120).map{Message(it%2==0,"$it")}
        val bounded=ChatRetention.bound(rows)
        assertEquals(100,bounded.size);assertEquals("21",bounded.first().text);assertEquals("120",bounded.last().text)
        assertEquals(ChatRetention.MAX_TEXT,ChatRetention.bound(listOf(Message(true,"x".repeat(15000)))).single().text.length)
    }
    @Test fun focusBlocksDoNotOverlapCalendarAndRespectStudyBudget(){
        val busy=listOf(BusyInterval(ms+30*60_000,ms+90*60_000),BusyInterval(ms+60*60_000,ms+120*60_000))
        val plan=FocusPlanner.plan(now,busy)
        assertTrue(plan.blocks.all{b->busy.none{b.start<it.end&&b.end>it.start}})
        assertEquals(210L,plan.blocks.filter{it.subject=="Web development"}.sumOf{(it.end-it.start)/60_000})
        assertEquals(90L,plan.blocks.filter{it.subject=="Python DSA"}.sumOf{(it.end-it.start)/60_000})
        assertEquals(0,plan.remainingMinutes)
    }
    @Test fun focusPlannerReportsNoAvailableTime(){
        val plan=FocusPlanner.plan(now,listOf(BusyInterval(ms-3600_000,ms+24*3600_000)))
        assertTrue(plan.blocks.isEmpty());assertEquals(300,plan.remainingMinutes)
    }
    @Test fun heapReturnsHighestRankedAndCapped(){
        val rows=(1..100).map{memory(it.toLong(),"Kotlin","Kotlin")}
        assertEquals(listOf(100L,99L,98L),MemorySearch.rank(rows,"Kotlin",3).map{it.id})
    }

}
