package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test

class WakePhraseTest {
    @Test fun rejectsUnaddressedSpeechAndSubstring(){
        val gate=WakePhraseGate()
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open YouTube",0))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("I said hey Jarvis open YouTube",1))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("hey jarvison open YouTube",2))
    }
    @Test fun prefixDispatchesOneCommand(){
        val gate=WakePhraseGate()
        assertEquals(WakePhraseGate.Decision.Command("open camera"),gate.accept("Hey Jarvis, open camera",10))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open camera",11))
    }
    @Test fun standaloneWakeArmsExactlyOneBoundedTurn(){
        val gate=WakePhraseGate()
        assertEquals(WakePhraseGate.Decision.Acknowledge,gate.accept("Hey Jarvis!",100))
        assertEquals(WakePhraseGate.Decision.Command("open YouTube"),gate.accept("open YouTube",3000))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open Google",4000))
    }
    @Test fun expiredWindowAndClearNeverDispatch(){
        val gate=WakePhraseGate()
        gate.accept("Hey Jarvis",0)
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open camera",15001))
        gate.accept("Hey Jarvis",20000);gate.clear()
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open camera",20001))
    }
    @Test fun stopWorksEvenWithoutWakePhrase(){
        val gate=WakePhraseGate()
        assertEquals(WakePhraseGate.Decision.Stop,gate.accept("stop listening",0))
        assertEquals(WakePhraseGate.Decision.Command("confirm"),gate.accept("Hey Jarvis confirm",1))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("confirm",2))
    }

    @Test fun recognitionReadyRefreshesWindowExactlyOnce(){
        val gate=WakePhraseGate()
        assertEquals(WakePhraseGate.Decision.Acknowledge,gate.accept("Hey Jarvis",1000))
        assertTrue(gate.recognitionReady(7000))
        assertTrue(gate.recognitionReady(14000))
        assertEquals(WakePhraseGate.Decision.Command("open camera"),gate.accept("open camera",21000))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open Google",21001))
        gate.accept("Hey Jarvis",30000)
        assertTrue(gate.recognitionReady(35000))
        assertTrue(gate.recognitionReady(45000))
        assertFalse(gate.recognitionReady(50001))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open camera",50002))
    }
    @Test fun lateReadyDoesNotRearmExpiredGate(){
        val gate=WakePhraseGate()
        gate.accept("Hey Jarvis",0)
        assertFalse(gate.recognitionReady(16000))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("open camera",16001))
    }
    @Test fun commonSpeechSpellingsAndPunctuation(){
        val gate=WakePhraseGate()
        for(phrase in listOf("Hay Jarvis","Hey Jar Viz!","hey jarves","HEY JARVIS.")){
            assertEquals(WakePhraseGate.Decision.Acknowledge,gate.accept(phrase,100))
            gate.clear()
        }
        assertEquals(WakePhraseGate.Decision.Command("open Facebook"),gate.accept("Hey Jarvis—open Facebook",200))
        assertEquals(WakePhraseGate.Decision.Stop,gate.accept("Hay Jarvis, stop listening",300))
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("Hey Jarvison",400))
    }
    @Test fun alternateHypothesesOnlyWakeNeverDispatchAlternateAction(){
        val gate=WakePhraseGate()
        assertEquals("Hey Jarvis",gate.chooseTranscript(listOf("hey Travis","Hey Jarvis"),0))
        assertEquals("hey Travis",gate.chooseTranscript(listOf("hey Travis","Hey Jarvis open camera"),0))
        assertEquals("Hey Jarvis open Google",gate.chooseTranscript(listOf("Hey Jarvis open Google","Hey Jarvis open camera"),0))
        assertEquals("stop listening",gate.chooseTranscript(listOf("stop listening","Hey Jarvis"),0))
        gate.accept("Hey Jarvis",100)
        assertEquals("open camera",gate.chooseTranscript(listOf("open camera","Hey Jarvis"),200))
    }
    @Test fun blankUtteranceDoesNotConsumeWakeWindow(){
        val gate=WakePhraseGate()
        gate.accept("Hey Jarvis",100)
        assertEquals(WakePhraseGate.Decision.Ignore,gate.accept("  ",200))
        assertEquals(WakePhraseGate.Decision.Command("open camera"),gate.accept("open camera",300))
    }
}
