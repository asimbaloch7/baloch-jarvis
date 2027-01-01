package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test

class ChatComposerPolicyTest {
    @Test fun ordinaryMessageIsReadyOnFirstSend() {
        assertTrue(ChatComposerPolicy.canSend("how are you", false, false, false))
        assertEquals("how are you", ChatComposerPolicy.outgoing(" how are you ", false, false, false))
    }
    @Test fun localCommandUsesSameSendPath() {
        assertEquals("open camera", ChatComposerPolicy.outgoing("open camera", false, false, false))
    }
    @Test fun blankMessageIsNeverSent() {
        assertFalse(ChatComposerPolicy.canSend(" \n ", false, false, false))
        assertNull(ChatComposerPolicy.outgoing("", false, false, false))
    }
    @Test fun busyOrVoiceModePreventsDuplicateSubmissions() {
        assertNull(ChatComposerPolicy.outgoing("hello", true, false, false))
        assertNull(ChatComposerPolicy.outgoing("hello", false, true, false))
        assertNull(ChatComposerPolicy.outgoing("hello", false, false, true))
    }
    @Test fun longMessageIsBounded() {
        assertEquals(ChatComposerPolicy.MAX_MESSAGE_LENGTH,
            ChatComposerPolicy.outgoing("x".repeat(13_000), false, false, false)?.length)
    }
}
