package com.balochcoder.assistant.domain

/** Wake phrase filters recognized speech inside an explicitly started microphone session.
 * It is not a biometric authenticator or an always-on hotword engine.
 */
class WakePhraseGate(private val commandWindowMs: Long = 15_000) {
    sealed interface Decision {
        data object Ignore : Decision
        data object Acknowledge : Decision
        data class Command(val text: String) : Decision
        data object Stop : Decision
    }
    private val prefix = Regex("(?i)^hey\\s+jarvis(?:[\\s,!.?:]+|$)")
    private var armedAt: Long? = null

    fun accept(raw: String, now: Long): Decision {
        val text = raw.trim()
        if (SystemCommands.parse(text) == SystemCommand.Stop) {
            clear(); return Decision.Stop
        }
        val match = prefix.find(text)
        if (match != null) {
            val rest = text.substring(match.range.last + 1).trim()
            if (rest.isBlank()) {
                armedAt = now
                return Decision.Acknowledge
            }
            clear()
            return Decision.Command(rest)
        }
        val armed = armedAt
        clear()
        return if (armed != null && now - armed in 0..commandWindowMs && text.isNotBlank())
            Decision.Command(text) else Decision.Ignore
    }

    fun clear() { armedAt = null }
}
