package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class AgentTest {
    private val now = ZonedDateTime.parse("2027-01-01T15:00:00+05:00[Asia/Karachi]")
    @Test fun taskCommand() { assertEquals(Plan(Tool.TASK,"Finish website"),OfflineAgent.plan("add task Finish website",now)) }
    @Test fun reminderTomorrow() {
        val plan = OfflineAgent.plan("remind me to study tomorrow at 20:00",now)!!
        assertEquals(Tool.REMINDER,plan.tool); assertEquals("study",plan.title)
        assertEquals(now.plusDays(1).withHour(20).toInstant().toEpochMilli(),plan.due)
    }
    @Test fun invalidDate() { assertNull(Dates.parseTime("today 24:30",now)); assertNull(Dates.parseTime("today 08:30",now)) }
    @Test fun futureRollsToTomorrow() { assertEquals(now.plusDays(1).withHour(8).toInstant().toEpochMilli(),Dates.parseTime("08:00",now)) }
    @Test fun draftRequiresBody() { assertNotNull(PlanPolicy.validate(Plan(Tool.CONTENT,"Test"))) }
    @Test fun rejectPastReminder() { assertNotNull(PlanPolicy.validate(Plan(Tool.REMINDER,"Expired",due=100),now=200)) }
    @Test fun unsupportedCommandIsNotExecuted() { assertNull(OfflineAgent.plan("erase everything",now)) }
    @Test fun followUpDraft() { val p=OfflineAgent.plan("follow up Waha Green",now)!!; assertEquals(Tool.FOLLOW_UP,p.tool); assertTrue(p.body.contains("Waha Green")); assertNull(PlanPolicy.validate(p)) }
}
