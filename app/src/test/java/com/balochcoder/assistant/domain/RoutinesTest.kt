package com.balochcoder.assistant.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RoutinesTest {
    private val catalog=RoutinePolicy.builtIns
    private fun ready(text:String)=(RoutinePolicy.resolve(text,catalog) as RoutineResolution.Ready).plan

    @Test fun defaultRoutinesAreValidAndNamedAliasesWork(){
        catalog.forEach{assertTrue(RoutinePolicy.validate(it) is RoutineResolution.Ready)}
        assertEquals("Learning session",ready("start my learning session").name)
        assertEquals("Learning session",ready("run routine learning session").name)
        assertEquals("Daily planning",ready("run daily planning").name)
    }
    @Test fun singleTimerAndBoundaries(){
        assertEquals(listOf(RoutineStep.Timer(25)),ready("set timer for 25 minutes").steps)
        assertTrue(RoutinePolicy.resolve("set timer for 0 minutes",catalog) is RoutineResolution.Invalid)
        assertTrue(RoutinePolicy.resolve("set timer for 181 minutes",catalog) is RoutineResolution.Invalid)
    }
    @Test fun orderedChainAndSearchPreserveIntent(){
        val plan=ready("open Google, then search YouTube for Python DSA and then set volume to 35 percent")
        assertEquals(3,plan.steps.size)
        assertEquals(RoutineStep.Device(DeviceCommand.Open("Google")),plan.steps[0])
        assertEquals(RoutineStep.Device(DeviceCommand.Search(DeviceCommand.Engine.YOUTUBE,"Python DSA")),plan.steps[1])
        assertEquals(RoutineStep.Device(DeviceCommand.Volume(DeviceCommand.VolumeMode.SET,35)),plan.steps[2])
    }
    @Test fun ordinaryChatAndSingleCommandsRemainOnOriginalRoute(){
        assertEquals(RoutineResolution.NotRoutine,RoutinePolicy.resolve("What happens then if Kotlin fails?",catalog))
        assertEquals(RoutineResolution.NotRoutine,RoutinePolicy.resolve("how are you",catalog))
        assertEquals(RoutineResolution.NotRoutine,RoutinePolicy.resolve("open camera",catalog))
        assertEquals(RoutineResolution.NotRoutine,RoutinePolicy.resolve("open Google and search for coding",catalog))
    }
    @Test fun rejectsUnsafeOrUnsupportedStepsBeforeAnyExecution(){
        listOf("open Google then close all tabs","open camera then tap send","open Google then dial 1234567","open camera then turn on Wi-Fi","open Google then type password","open Google then unlock phone").forEach{
            assertTrue(it,RoutinePolicy.resolve(it,catalog) is RoutineResolution.Invalid)
        }
        assertNull(RoutinePolicy.parseStep("open wallet"))
        assertNull(RoutinePolicy.parseStep("open camera; open YouTube"))
    }
    @Test fun invalidOrExcessiveStepsAndNamesAreRejected(){
        assertTrue(RoutinePolicy.validate(RoutineDefinition("Test",List(6){"open camera"})) is RoutineResolution.Invalid)
        assertTrue(RoutinePolicy.validate(RoutineDefinition("",listOf("open camera"))) is RoutineResolution.Invalid)
        assertTrue(RoutinePolicy.resolve("run routine unknown",catalog) is RoutineResolution.Invalid)
    }
    @Test fun runnerExecutesEachStepInOrderAndStopsOnFailure()=runBlocking{
        val plan=ready("set volume to 30 percent then open Google then go home")
        val visited=mutableListOf<RoutineStep>()
        val result=RoutineRunner.execute(plan){ step ->
            visited.add(step)
            RoutineStepResult(visited.size!=2,if(visited.size==2)"Failed." else "OK.")
        }
        assertEquals(plan.steps.take(2),visited)
        assertEquals(1,result.completed)
        assertEquals(3,result.total)
    }
    @Test fun routineReportsChangedDataAndRefusesTamperedPlan()=runBlocking{
        val plan=ready("set timer for 25 minutes then go home")
        val ok=RoutineRunner.execute(plan){RoutineStepResult(true,"OK",it is RoutineStep.Timer)}
        assertTrue(ok.changedData)
        assertEquals(2,ok.completed)
        var calls=0
        val invalid=RoutineRunner.execute(plan.copy(steps=plan.steps.reversed())){calls++;RoutineStepResult(true,"OK")}
        assertEquals(0,calls)
        assertEquals(0,invalid.completed)
    }
}
