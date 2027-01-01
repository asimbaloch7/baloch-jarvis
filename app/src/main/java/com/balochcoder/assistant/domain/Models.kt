package com.balochcoder.assistant.domain

import java.time.*
import java.time.format.DateTimeFormatter

enum class Kind { TASK, REMINDER, MEMORY, PROJECT, CONTENT, FOLLOW_UP }
data class Entry(val id: Long, val kind: Kind, val title: String, val body: String = "",
    val project: String = "", val due: Long? = null, val done: Boolean = false, val created: Long = System.currentTimeMillis())

enum class Tool { TASK, REMINDER, MEMORY, PROJECT, CONTENT, FOLLOW_UP, OPEN, ANSWER }
data class Plan(val tool: Tool, val title: String, val body: String = "", val project: String = "", val due: Long? = null)
data class Message(val user: Boolean, val text: String)

object Dates {
    val format: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, HH:mm")
    fun label(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(format)
    fun parseTime(input: String, now: ZonedDateTime = ZonedDateTime.now()): Long? {
        val match = Regex("""(?i)^(?:(today|tomorrow)\s+)?(\d{1,2}):(\d{2})(?:\s*(am|pm))?$""").matchEntire(input.trim()) ?: return null
        val (day, hh, mm, ap) = match.destructured
        var hour = hh.toInt(); val minute = mm.toInt()
        if (ap.isNotEmpty()) {
            if (hour !in 1..12) return null
            hour = hour % 12 + if (ap.equals("pm", true)) 12 else 0
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        var date = now.toLocalDate().plusDays(if (day.equals("tomorrow", true)) 1 else 0)
        var due = date.atTime(hour, minute).atZone(now.zone)
        if (day.isEmpty() && !due.isAfter(now)) {
            date = date.plusDays(1); due = date.atTime(hour, minute).atZone(now.zone)
        }
        return due.toInstant().toEpochMilli().takeIf { due.isAfter(now) }
    }
}
object OfflineAgent {
    fun plan(raw: String, now: ZonedDateTime = ZonedDateTime.now()): Plan? {
        val text = raw.trim()
        fun after(prefix: String) = text.substring(prefix.length).trim().take(500)
        val lower = text.lowercase()
        if (lower.startsWith("remind me to ")) {
            val body = text.substring(13)
            val parts = Regex("""(?i)^(.+?)\s+(?:(today|tomorrow)\s+)?(?:at\s+)?(\d{1,2}:\d{2}(?:\s*(?:am|pm))?)$""").matchEntire(body)
            if (parts != null) {
                val due = Dates.parseTime(listOf(parts.groupValues[2], parts.groupValues[3]).filter { it.isNotBlank() }.joinToString(" "), now)
                if (due != null) return Plan(Tool.REMINDER, parts.groupValues[1].trim().removeSuffix(" at").take(160), due = due)
            }
            return Plan(Tool.ANSWER, "Use a future time, for example: remind me to study tomorrow 20:00")
        }
        val prefix = listOf("create a task " to Tool.TASK, "create task " to Tool.TASK, "add a task " to Tool.TASK, "add task " to Tool.TASK, "task " to Tool.TASK, "remember " to Tool.MEMORY,
            "save a note " to Tool.MEMORY, "save note " to Tool.MEMORY, "create a project " to Tool.PROJECT, "create project " to Tool.PROJECT, "new project " to Tool.PROJECT, "project " to Tool.PROJECT,
            "open " to Tool.OPEN, "draft reel " to Tool.CONTENT, "follow up " to Tool.FOLLOW_UP)
            .firstOrNull { lower.startsWith(it.first) } ?: return null
        val value = after(prefix.first).takeIf { it.isNotBlank() } ?: return null
        val tool = prefix.second
        return when(tool) {
            Tool.CONTENT -> Plan(tool,value.take(160), Drafts.content(value))
            Tool.FOLLOW_UP -> Plan(tool,value.take(160), Drafts.followUp(value))
            Tool.MEMORY -> Plan(tool,value.take(80),value)
            else -> Plan(tool,value.take(160))
        }
    }
}
object Drafts {
    fun content(topic: String) = "Hook: What is $topic, and why should you care?\n\nExplain the problem in one simple sentence.\nShow a practical example.\nEnd with one useful takeaway.\n\nCaption: Let's explore $topic. What would you like to learn next?"
    fun followUp(client: String) = "Hi $client,\n\nI wanted to follow up on our previous discussion and check whether you have any updates or questions. I'd be happy to discuss the next steps at your convenience.\n\nBest regards,\nBaloch Coder"
}
object PlanPolicy {
    fun validate(plan: Plan, now: Long = System.currentTimeMillis()): String? {
        if (plan.title.isBlank() || plan.title.length > 300 || plan.body.length > 12000 || plan.project.length > 160) return "The proposed action has invalid fields."
        if (plan.tool == Tool.REMINDER && (plan.due == null || plan.due <= now)) return "Choose a future reminder time."
        if (plan.tool != Tool.REMINDER && plan.tool !in setOf(Tool.TASK,Tool.FOLLOW_UP) && plan.due != null) return "Unexpected deadline."
        if (plan.tool in setOf(Tool.TASK,Tool.FOLLOW_UP) && plan.due != null && plan.due <= now) return "Choose a future deadline."
        if (plan.tool in setOf(Tool.CONTENT, Tool.FOLLOW_UP) && plan.body.isBlank()) return "The proposed draft is empty."
        if (plan.tool == Tool.OPEN && plan.title.length > 100) return "Choose a supported app."
        return null
    }
}
