package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class WeekAgendaTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private val friday = LocalDate.of(2027, 1, 1)
    private fun due(day:LocalDate,hour:Int=9)=day.atTime(hour,0).atZone(zone).toInstant().toEpochMilli()
    @Test fun weekCrossesNewYearAndStartsMonday() {
        val days=WeekAgenda.days(emptyList(),friday,zone)
        assertEquals(7,days.size)
        assertEquals(LocalDate.of(2026,12,28),days.first().date)
        assertEquals(LocalDate.of(2027,1,3),days.last().date)
        assertTrue(days.all{it.items.isEmpty()&&it.openCount==0})
    }
    @Test fun includesOnlyDatedSchedulableEntriesInWeek() {
        val rows=listOf(
            Entry(1,Kind.TASK,"Study",due=due(friday)),
            Entry(2,Kind.REMINDER,"Call",due=due(friday)),
            Entry(3,Kind.FOLLOW_UP,"Client",due=due(friday)),
            Entry(4,Kind.TASK,"No deadline"),
            Entry(5,Kind.MEMORY,"Memory",due=due(friday)),
            Entry(6,Kind.PROJECT,"Project",due=due(friday)),
            Entry(7,Kind.TASK,"Next week",due=due(friday.plusDays(7)))
        )
        val days=WeekAgenda.days(rows,friday,zone)
        assertEquals(listOf(1L,2L,3L),days.flatMap{it.items}.map{it.id})
        assertEquals(3,days.single{it.date==friday}.openCount)
    }
    @Test fun completedEntriesAreVisibleButNotCountedOpen() {
        val rows=listOf(Entry(1,Kind.TASK,"Done",due=due(friday,8),done=true),
            Entry(2,Kind.TASK,"Later",due=due(friday,11)),Entry(3,Kind.REMINDER,"Earlier",due=due(friday,9)))
        val day=WeekAgenda.days(rows,friday,zone).single{it.date==friday}
        assertEquals(2,day.openCount)
        assertEquals(listOf(3L,2L,1L),day.items.map{it.id})
    }
    @Test fun localDateUsesDeviceZoneNotUtc() {
        val ms=Instant.parse("2026-12-31T22:00:00Z").toEpochMilli()
        val row=Entry(1,Kind.REMINDER,"After midnight",due=ms)
        assertEquals(listOf(1L),WeekAgenda.days(listOf(row),friday,zone).single{it.date==friday}.items.map{it.id})
        assertEquals(listOf(1L),WeekAgenda.days(listOf(row),friday,ZoneOffset.UTC).single{it.date==friday.minusDays(1)}.items.map{it.id})
    }
    @Test fun nextAndPreviousWeekDoNotLeakOtherDates() {
        val rows=listOf(Entry(1,Kind.TASK,"Current",due=due(friday)),Entry(2,Kind.TASK,"Next",due=due(friday.plusWeeks(1))))
        assertEquals(listOf(1L),WeekAgenda.days(rows,friday,zone).flatMap{it.items}.map{it.id})
        assertEquals(listOf(2L),WeekAgenda.days(rows,friday.plusWeeks(1),zone).flatMap{it.items}.map{it.id})
        assertTrue(WeekAgenda.days(rows,friday.minusWeeks(1),zone).all{it.items.isEmpty()})
    }
}
