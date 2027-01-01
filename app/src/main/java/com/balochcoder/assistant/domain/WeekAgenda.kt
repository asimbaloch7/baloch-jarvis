package com.balochcoder.assistant.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Read-only projection of local saved deadlines. Never creates dates or calendar events. */
data class AgendaDay(val date: LocalDate, val items: List<Entry>) {
    val openCount: Int get() = items.count { !it.done }
}
object WeekAgenda {
    fun startOfWeek(date: LocalDate): LocalDate =
        date.minusDays((date.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

    fun days(entries: List<Entry>, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<AgendaDay> {
        val start = startOfWeek(date)
        val end = start.plusDays(6)
        val grouped = entries.asSequence()
            .filter { it.kind in setOf(Kind.TASK, Kind.REMINDER, Kind.FOLLOW_UP) && it.due != null }
            .map { Instant.ofEpochMilli(it.due!!).atZone(zone).toLocalDate() to it }
            .filter { (day, _) -> day in start..end }
            .groupBy({ it.first }, { it.second })
        return (0L..6L).map { offset ->
            val day = start.plusDays(offset)
            AgendaDay(day, grouped[day].orEmpty().sortedWith(compareBy<Entry> { it.done }.thenBy { it.due }.thenBy { it.id }))
        }
    }
}
