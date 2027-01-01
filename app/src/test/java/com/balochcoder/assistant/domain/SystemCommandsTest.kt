package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test

class SystemCommandsTest {
    @Test fun navigationAliases(){
        assertEquals(SystemCommand.Navigation.BACK,SystemCommands.parse("Hey Jarvis, go back!"))
        assertEquals(SystemCommand.Navigation.HOME,SystemCommands.parse("go home"))
        assertEquals(SystemCommand.Navigation.RECENTS,SystemCommands.parse("open recent apps"))
        assertEquals(SystemCommand.Navigation.ASSISTANT,SystemCommands.parse("return to assistant"))
        assertEquals(SystemCommand.Navigation.QUICK_SETTINGS,SystemCommands.parse("open quick settings"))
    }
    @Test fun browserAndRecentCommandsRequireConfirmation(){
        for(text in listOf("close all tabs","clear all tasks","close all apps")){
            assertTrue(SystemCommands.requiresConfirmation(SystemCommands.parse(text)!!))
        }
        assertFalse(SystemCommands.requiresConfirmation(SystemCommand.Navigation.BACK))
    }
    @Test fun tapsAndDictation(){
        assertEquals(SystemCommand.Tap("Library"),SystemCommands.parse("tap Library"))
        assertEquals(SystemCommand.Dictate("Hello Asim"),SystemCommands.parse("type Hello Asim"))
        assertEquals(SystemCommand.Direction.DOWN,SystemCommands.parse("scroll down"))
        assertNull(SystemCommands.parse("tap Send and delete"))
        assertTrue(SystemCommands.requiresConfirmation(SystemCommand.Tap("Send")))
        assertTrue(SystemCommands.protectedLabel("Allow permission"))
        assertTrue(SystemCommands.protectedLabel("Enter password"))
        assertTrue(SystemCommands.protectedDictation("my API key"))
    }
    @Test fun noImplicitModelOrCompoundNavigation(){
        assertNull(SystemCommands.parse("go back and open camera"))
        assertNull(SystemCommands.parse("open YouTube"))
        assertNull(SystemCommands.parse("show tasks"))
        assertEquals(SystemCommand.Stop,SystemCommands.parse("stop listening"))
    }
    @Test fun confirmationIsSingleUse(){
        val gate=ConfirmationGate()
        gate.stage(SystemCommand.Navigation.CLOSE_ALL_TABS,100,"chrome")
        assertNull(gate.consume(110,"youtube"))
        assertNull(gate.consume(111,"chrome"))
        gate.stage(SystemCommand.Navigation.CLOSE_ALL_TABS,100,"chrome")
        assertEquals(SystemCommand.Navigation.CLOSE_ALL_TABS,gate.consume(200,"chrome"))
        assertNull(gate.consume(201,"chrome"))
    }
    @Test fun confirmationExpiresAndCanBeCleared(){
        val gate=ConfirmationGate(20_000)
        gate.stage(SystemCommand.Navigation.CLOSE_ALL_APPS,100)
        assertNull(gate.peek(20_101))
        gate.stage(SystemCommand.Navigation.CLOSE_ALL_APPS,300)
        gate.clear()
        assertNull(gate.peek(301))
        assertTrue(SystemCommands.confirmation("Confirm!"))
        assertFalse(SystemCommands.confirmation("yes and open YouTube"))
        assertTrue(SystemCommands.cancellation("cancel"))
    }
}
