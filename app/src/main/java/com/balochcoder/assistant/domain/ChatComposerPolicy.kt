package com.balochcoder.assistant.domain

/** Shared guard for the composer Send icon and keyboard Send action. */
object ChatComposerPolicy {
    const val MAX_MESSAGE_LENGTH = 12_000

    fun canSend(raw: String, busy: Boolean, voiceActive: Boolean, systemVoiceActive: Boolean): Boolean =
        !busy && !voiceActive && !systemVoiceActive && raw.isNotBlank()

    fun outgoing(raw: String, busy: Boolean, voiceActive: Boolean, systemVoiceActive: Boolean): String? =
        if (canSend(raw, busy, voiceActive, systemVoiceActive)) raw.trim().take(MAX_MESSAGE_LENGTH)
        else null
}
