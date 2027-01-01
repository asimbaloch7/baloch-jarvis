package com.balochcoder.assistant.domain

import java.util.Locale

data class RoutineDefinition(val name: String, val commands: List<String>, val builtIn: Boolean = false)

sealed interface RoutineStep {
    data class Device(val command: DeviceCommand) : RoutineStep
    data class Timer(val minutes: Int) : RoutineStep
    data object ReadTasks : RoutineStep
    data object ReadProjects : RoutineStep
    data object Home : RoutineStep
    data object Back : RoutineStep
}

data class RoutinePlan(val name: String, val commands: List<String>, val steps: List<RoutineStep>)

sealed interface RoutineResolution {
    data object NotRoutine : RoutineResolution
    data class Invalid(val message: String) : RoutineResolution
    data class Ready(val plan: RoutinePlan) : RoutineResolution
}

/** A deterministic, bounded allow-list. No model-generated step or arbitrary accessibility tap enters this parser. */
object RoutinePolicy {
    const val MAX_STEPS = 5
    const val MAX_CUSTOM = 20
    const val MAX_NAME = 40
    const val MAX_STEP_CHARS = 220
    private val separator = Regex("(?i)\\s+(?:and\\s+then|then)\\s+")
    private val timer = Regex("(?i)^(?:set|start) (?:a )?timer (?:for )?(\\d{1,3}) minutes?$")
    private val namePattern = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{0,39}")
    private val explicitName = Regex("(?i)^(?:run|start) (?:my )?(?:routine )?(.+)$")
    private val chainLead = Regex("(?i)^(?:open|launch|start|search|google|navigate|find|set|turn|increase|decrease|mute|unmute|volume|show|read|go|back|home|close|tap|click|press|delete|call|dial|type|dictate|run)\\b")
    private val explicitRoutine = Regex("(?i)^(?:run|start) (?:my )?routine(?:\\s|$)")
    private val stopNames = setOf("stop", "help", "routine", "jarvis")
    private val blockedApp = Regex("(?i)\\b(password|credential|payment|wallet|banking|package installer|uninstall|factory reset)\\b")

    val builtIns = listOf(
        RoutineDefinition("Learning session", listOf("set timer for 25 minutes", "set volume to 35 percent", "search YouTube for Python DSA"), true),
        RoutineDefinition("Daily planning", listOf("show today", "open calendar"), true),
        RoutineDefinition("Developer workspace", listOf("show projects", "open GitHub"), true)
    )

    fun key(name: String) = name.trim().lowercase(Locale.ROOT)
    fun cleanName(name: String) = name.trim().replace(Regex("\\s+"), " ")
    fun validateName(name: String): String? =
        if (name.length !in 1..MAX_NAME || !namePattern.matches(name) || key(name) in stopNames)
            "Use a routine name of 1–40 letters, numbers, spaces, hyphens or underscores." else null

    fun parseStep(raw: String): RoutineStep? {
        val value = raw.trim().trimEnd(',', '.', '!', '?').trim()
        if (value.isBlank() || value.length > MAX_STEP_CHARS || separator.containsMatchIn(value) || '\n' in value || ';' in value) return null
        timer.matchEntire(value)?.groupValues?.get(1)?.toIntOrNull()?.let {
            return if (it in 1..180) RoutineStep.Timer(it) else null
        }
        when (key(value)) {
            "show today", "read tasks", "show tasks" -> return RoutineStep.ReadTasks
            "show projects", "read projects" -> return RoutineStep.ReadProjects
        }
        when (SystemCommands.parse(value)) {
            SystemCommand.Navigation.HOME -> return RoutineStep.Home
            SystemCommand.Navigation.BACK -> return RoutineStep.Back
            null -> Unit
            else -> return null
        }
        val device = DeviceCommands.parse(value) ?: return null
        return when (device) {
            is DeviceCommand.Open -> if (!blockedApp.containsMatchIn(device.app) && !SystemCommands.protectedLabel(device.app)) RoutineStep.Device(device) else null
            is DeviceCommand.Search, is DeviceCommand.Volume, is DeviceCommand.Torch -> RoutineStep.Device(device)
            else -> null
        }
    }

    fun validate(definition: RoutineDefinition): RoutineResolution {
        validateName(definition.name)?.let { return RoutineResolution.Invalid(it) }
        if (definition.commands.size !in 1..MAX_STEPS) return RoutineResolution.Invalid("A routine needs 1–$MAX_STEPS commands.")
        val steps = ArrayList<RoutineStep>(definition.commands.size)
        val commands = definition.commands.map { it.trim() }
        for ((index, command) in commands.withIndex()) {
            val step = parseStep(command) ?: return RoutineResolution.Invalid("Step ${index + 1} is unsupported. Use app launch, search, volume, flashlight, timer, show today, show projects, Home or Back.")
            steps.add(step)
        }
        return RoutineResolution.Ready(RoutinePlan(definition.name, commands, steps))
    }

    fun resolve(raw: String, catalog: List<RoutineDefinition>): RoutineResolution {
        val value = raw.trim().trimEnd(',', '.', '!', '?').trim()
        val name = explicitName.matchEntire(value)?.groupValues?.get(1)?.trim()
        if (name != null) {
            catalog.firstOrNull { key(it.name) == key(name) }?.let { return validate(it) }
            if (explicitRoutine.containsMatchIn(value)) return RoutineResolution.Invalid("Routine not found. Open More → Routines to see saved routines.")
        }
        if (value.startsWith("set timer", true) || value.startsWith("start timer", true) || value.startsWith("set a timer", true) || value.startsWith("start a timer", true)) {
            if (!separator.containsMatchIn(value)) return validate(RoutineDefinition("Timer", listOf(value)))
        }
        if (!separator.containsMatchIn(value)) return RoutineResolution.NotRoutine
        // Ordinary questions containing the word "then" should still go to Gemini.
        if (value.length > 1200) return if(chainLead.containsMatchIn(value)) RoutineResolution.Invalid("Routine is too long.") else RoutineResolution.NotRoutine
        val parts = separator.split(value)
        if (parseStep(parts.first()) == null && !chainLead.containsMatchIn(parts.first())) return RoutineResolution.NotRoutine
        return validate(RoutineDefinition("Quick routine", parts))
    }
}

data class RoutineStepResult(val success: Boolean, val message: String, val changedData: Boolean = false)
data class RoutineRunResult(val completed: Int, val total: Int, val messages: List<String>, val changedData: Boolean) {
    fun summary(): String = "Routine: $completed/$total steps completed. " + messages.joinToString(" ").take(1000)
}

/** Executes only validated steps in order, stops immediately on a failed step, never retries a side effect. */
object RoutineRunner {
    suspend fun execute(plan: RoutinePlan, runStep: suspend (RoutineStep) -> RoutineStepResult): RoutineRunResult {
        val checked = RoutinePolicy.validate(RoutineDefinition(plan.name, plan.commands)) as? RoutineResolution.Ready
        if (checked == null || checked.plan.steps != plan.steps)
            return RoutineRunResult(0, plan.commands.size, listOf("Invalid routine. Nothing ran."), false)
        var completed = 0
        var changed = false
        val messages = mutableListOf<String>()
        for ((index, step) in plan.steps.withIndex()) {
            val result = runStep(step)
            messages += "Step ${index + 1}: ${result.message}"
            changed = changed || result.changedData
            if (!result.success) break
            completed++
        }
        return RoutineRunResult(completed, plan.steps.size, messages, changed)
    }
}
