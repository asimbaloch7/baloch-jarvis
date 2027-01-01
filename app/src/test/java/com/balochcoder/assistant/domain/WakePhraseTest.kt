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
}
