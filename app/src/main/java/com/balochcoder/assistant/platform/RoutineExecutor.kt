package com.balochcoder.assistant.platform

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.balochcoder.assistant.data.Store
import com.balochcoder.assistant.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex

/** Process-wide exclusive runner; neither Gemini nor unconfirmed plans can call this adapter. */
class RoutineExecutor(context: Context) {
    private val app = context.applicationContext
    companion object { private val running = Mutex() }

    suspend fun run(plan: RoutinePlan, progress: (Int, Int) -> Unit = { _, _ -> }): RoutineRunResult {
        if (!running.tryLock()) return RoutineRunResult(0, plan.steps.size, listOf("Another routine is running."), false)
        try {
            var index = 0
            return RoutineRunner.execute(plan) { step ->
                currentCoroutineContext().ensureActive()
                progress(++index, plan.steps.size)
                // A small bounded delay between launches helps Android switch activities; it is not UI synchronization.
                if (index > 1) delay(450)
                try {
                    withTimeout(3_500) { executeStep(step, plan.name) }
                } catch (_: TimeoutCancellationException) {
                    RoutineStepResult(false, "Timed out; remaining steps skipped. Check whether this step took effect.")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    RoutineStepResult(false, "Android could not complete the step. Remaining steps skipped.")
                }
            }
        } finally { running.unlock() }
    }

    private suspend fun executeStep(step: RoutineStep, routineName: String): RoutineStepResult {
        val access = JarvisAccessibilityService.current()
            ?: return RoutineStepResult(false, "Enable Jarvis voice navigation in Accessibility first.")
        if (!access.unlocked()) return RoutineStepResult(false, "Phone is locked. Unlock it manually.")
        return when (step) {
            is RoutineStep.Device -> {
                val result = access.device(step.command)
                RoutineStepResult(result.success, result.message)
            }
            RoutineStep.Home -> {
                val ok = access.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                RoutineStepResult(ok, if (ok) "Opened Home." else "Home is unavailable.")
            }
            RoutineStep.Back -> {
                val ok = access.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                RoutineStepResult(ok, if (ok) "Went back." else "Back is unavailable.")
            }
            RoutineStep.ReadTasks -> {
                val rows = withContext(Dispatchers.IO) { Store(app).use { it.recent(Kind.TASK, 5, pendingOnly = true) } }
                RoutineStepResult(true, if (rows.isEmpty()) "No pending tasks." else "Tasks: " + rows.joinToString(". ") { it.title.take(100) })
            }
            RoutineStep.ReadProjects -> {
                val rows = withContext(Dispatchers.IO) { Store(app).use { it.recent(Kind.PROJECT, 5) } }
                RoutineStepResult(true, if (rows.isEmpty()) "No projects." else "Projects: " + rows.joinToString(". ") { it.title.take(100) })
            }
            is RoutineStep.Timer -> {
                if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    return RoutineStepResult(false, "Enable reminder notifications first.")
                val entry = Entry(0, Kind.REMINDER, "$routineName · ${step.minutes}-minute timer finished", due = System.currentTimeMillis() + step.minutes * 60_000L)
                withContext(Dispatchers.IO) {
                    Store(app).use { db ->
                        val id = db.add(entry)
                        try { Reminders.setup(app); Reminders(app).schedule(entry.copy(id = id)) }
                        catch (e: Exception) { db.remove(id); throw e }
                    }
                }
                RoutineStepResult(true, "Scheduled a ${step.minutes}-minute reminder. Android may delay delivery.", true)
            }
        }
    }
}
