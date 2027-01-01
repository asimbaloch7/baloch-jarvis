package com.balochcoder.assistant.domain

object VoicePolicy {
    enum class Decision { APPROVE, CANCEL, STOP, OTHER }
    fun decision(text: String): Decision = when(text.trim().lowercase().trimEnd('.', '!', '?')) {
        "yes", "approve", "confirm", "yes approve", "yes please", "do it" -> Decision.APPROVE
        "no", "cancel", "cancel action", "don't do it", "no thanks" -> Decision.CANCEL
        "stop listening", "end conversation", "stop voice", "goodbye", "end call" -> Decision.STOP
        else -> Decision.OTHER
    }
}
