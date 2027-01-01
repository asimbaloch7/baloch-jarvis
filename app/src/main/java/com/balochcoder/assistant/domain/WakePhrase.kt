package com.balochcoder.assistant.domain

/**
 * Bounded, explicitly started speech gate. The follow-up window is refreshed
 * once, when the recognizer becomes ready AFTER the acknowledgement.
 * This is neither speaker authentication nor an always-on hotword detector.
 */
class WakePhraseGate(private val commandWindowMs: Long = 15_000) {
    sealed interface Decision {
        data object Ignore : Decision
        data object Acknowledge : Decision
        data class Command(val text: String) : Decision
        data object Stop : Decision
    }
    // Narrow, common recognition spellings; anchored to the beginning, never
    // fuzzy-match arbitrary sentences or accept a name embedded in a word.
    private val prefix = Regex("(?i)^(?:hey|hay)\\s+jar\\s*(?:vis|viz|ves)(?:[\\s,!.?:;—–-]+|$)")
    private var armedAt: Long? = null
    private var waitingForReady = false

    fun isArmed(now: Long): Boolean {
        val armed = armedAt ?: return false
        if (now - armed !in 0..commandWindowMs) {
            clear()
            return false
        }
        return true
    }

    /** A single refresh excludes the short TTS/recognizer startup delay.
     * Retries must not keep the gate open indefinitely. */
    fun recognitionReady(now: Long): Boolean {
        if (!isArmed(now)) return false
        if (waitingForReady) {
            armedAt = now
            waitingForReady = false
        }
        return true
    }

    /** An alternate hypothesis may wake the gate, but may never dispatch
     * a different command from the primary recognized utterance. */
    fun chooseTranscript(hypotheses: List<String>, now: Long): String {
        val candidates = hypotheses.map(String::trim).filter(String::isNotBlank)
        val primary = candidates.firstOrNull().orEmpty()
        if (isArmed(now) || prefix.containsMatchIn(primary) ||
            SystemCommands.parse(primary) == SystemCommand.Stop) return primary
        return candidates.drop(1).firstOrNull { prefix.matches(it) } ?: primary
    }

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
                waitingForReady = true
                return Decision.Acknowledge
            }
            clear()
            return if (SystemCommands.parse(rest) == SystemCommand.Stop) Decision.Stop
                else Decision.Command(rest)
        }
        if (text.isBlank()) return Decision.Ignore
        val armed = isArmed(now)
        clear()
        return if (armed) Decision.Command(text) else Decision.Ignore
    }

    fun clear() { armedAt = null; waitingForReady = false }
}
