# Routines and wake phrase — v0.4.0

## First use (Galaxy A16)

1. Update with `adb install -r BalochJarvis-v0.4.0-debug.apk`. Do not uninstall. Open Jarvis.
2. If requested, enable Baloch Jarvis voice navigation through Settings → Accessibility → Installed apps → Baloch Jarvis. Enable microphone and notifications only if you want the corresponding functionality.
3. More → Routines → Run on Learning session. Review the three steps and tap Run routine. If YouTube is unavailable, the search adapter may open a browser instead. Return to Jarvis to see the result.
4. Create your own routine with New routine. Use one supported command per line; custom routines persist locally. Example name: Kotlin study; steps:
   - set timer for 30 minutes
   - set volume to 35 percent
   - search YouTube for Kotlin coroutines
5. In Agent, type “run Kotlin study”, or chain “set volume to 35 percent then open Google and search for Kotlin”. Review and approve. For standalone timers use “set timer for 25 minutes”.
6. Stop a running routine from the app when available. Earlier completed side effects remain; no rollback or repeat is performed automatically.

## Voice activation

In Agent, tap the blue voice button and choose Start Hey Jarvis mode. Leave the screen unlocked. The foreground-service notification and Android privacy indicator show microphone activity. Say “Hey Jarvis, open camera”, or say “Hey Jarvis”, wait for the acknowledgement, then issue one command within 15 seconds. While the service is active, this works when other apps are foregrounded. Routine example: “Hey Jarvis, run learning session”; after hearing the preview, “Hey Jarvis, confirm”. Unprefixed unrelated speech is ignored unless the short command window is open. Say “stop listening” or tap Stop to end. Ordinary system-wide voice is still available without the prefix.

Wake mode uses Android SpeechRecognizer rather than a dedicated low-power always-on hotword model. On-device recognizer is preferred when supported; provider availability and network use are device-dependent. A voice session can end early due to provider errors, silence, lock/screen-off, revoked access or system service termination; it cannot run longer than ten minutes (ordinary system voice: thirty). No automatic startup or listening when the session is off, no speaker authentication and no bypass of locked or protected screens. Voice recognition is turn-taking, not simultaneous speech and listening.

## Supported steps

- App launch (by supported name); Google/YouTube/web search.
- Media volume or flashlight control.
- Reminder timer from 1 to 180 minutes, stored as an approximate reminder; subject to Android alarm and notification restrictions.
- Read today's tasks or projects, Home or Back.

Maximum five steps per routine, 20 custom routines, bounded 40-character names and 220-character commands. Names are case-insensitive. Built-in definitions cannot be overwritten. The routine executor deliberately excludes generalized accessibility tapping/typing, deletion, dismissal, calls, money transfers and arbitrary settings changes. Some Android intent launches cannot confirm whether the destination rendered or loaded successfully. Launches and system UI actions can be blocked by Android or OEM restrictions.

## Engineering

`RoutinePolicy` parses explicit local commands into sealed typed steps and validates the entire sequence before approval. Ordinary questions containing “then” can use the normal chat route. `RoutineStore` persists only validated custom definitions in app-private preferences with synchronized writes and bounded size. `RoutineRunner` revalidates the plan, executes sequentially and stops on first failure. A process-wide coroutine mutex prevents concurrent routine execution from independent entry points. `RoutineExecutor` checks unlocked/connected state before each step, applies per-step timeouts, performs database operations off the main thread and spaces sequential requests. Each successful step is counted; if the user cancels or the phone locks, some prior steps may already have completed. No cloud call is made for routine interpretation/execution. The separate `WakePhraseGate` is a pure Kotlin testable state machine using monotonic elapsed time. No raw audio or wake-phrase transcript is added to Gemini by this mode.

The existing chat composer, credential store, private SQLite workspace and application ID remain unchanged. The previous cloud-chat API consent behavior remains unchanged. Chat history is still transient; persistent chat history, screen understanding, dynamic AI-created routines, default assistant integration and production-grade deployment are future work.

## Regression and device checklist

- Verify previously saved API key, tasks, memories, projects and drafts after in-place update.
- Verify direct typed Send still works without a second cloud confirmation; local commands and regular voice still work.
- Run and cancel each built-in routine. Add, edit, restart the app, run and delete a custom routine. Reject invalid or excessive steps; verify failed execution stops later steps.
- Test wake gate with unrelated speech, an exact prefix and standalone wake phrase followed by a command. Test confirmation, stop, app switching, screen lock and session timeout.
- Verify timer permission, approximate delivery, behavior if accessibility is disabled, and interruption by screen-off.
- These on-device checks have not been executed in the build environment. Unit tests exercise the domain policy, ordered execution and wake gate rather than Android UI, live microphone behavior or sustained device performance.
