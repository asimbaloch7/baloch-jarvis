# Jarvis Orbit — v1.1.0 design and acceptance checklist

## Design decisions

- The original Orbit emblem, amber-on-charcoal controls, cream overview, mint memory accent, lilac projects, blue reminders and coral follow-ups make the app distinct from the inspiration screenshots.
- One reusable theme, icon system, surface, entry card, and navigation dock share spacing, text styles, and color roles. The center Agent tab is the primary action. Native Compose semantics and icons with descriptions support accessibility; actual TalkBack and large-font behavior require a device check.
- The overview counts are totals of stored tasks and reminders, not a productivity score. WeekAgenda is a pure read-only domain projection of actual deadlines in the local timezone (Monday start, selected date, chronological priority with open entries first). Dots indicate saved deadlines; the selected day's first three entries form a compact preview. Existing task/reminder/draft lists retain full records. No new data schema, recurrence, or synchronization was introduced.
- The composer is pinned independently to the message history and uses IME padding; header and dock hide while typing, not the Send/voice buttons. No behavioral changes to ChatComposerPolicy, permissions, voice service (apart from its notification icon), Gemini, encrypted history/credentials or integrations.

## Install and inspect on the Galaxy A16

Install the supplied debug APK over v1.0.0 using the same signature:
```powershell
adb devices
adb install -r .\BalochJarvis-v1.1.0-debug.apk
```
Do not uninstall. If a signature mismatch occurs, stop rather than clearing data.

### Device acceptance

- [ ] Launch; verify app icon, typography, contrast, system bars, and five dock tabs.
- [ ] Today shows saved counts, zero state when appropriate, actual local deadlines, correct selected day and previous/next week (including December/January).
- [ ] Create/complete task; counts and project progress update. Add a reminder using a date/time. Inspect daily planner and optional calendar access.
- [ ] Agent: tap suggested commands; type a multiline message with the Samsung keyboard visible. Ensure Send and voice remain visible; send once via keyboard and once via icon. Verify response and no extra send confirmation.
- [ ] Agent: check local phone command, cloud reply, action approval and refusal/cancel, chat voice, and authorized system-wide voice. Confirm the system microphone session indicator stays visible and lock/Stop ends it.
- [ ] Projects: add project, add task, complete task, delete test task.
- [ ] Memory: save a note, search, delete test note; ensure prior notes are retained.
- [ ] More: Inbox, Drafts, Routines, Developer and Settings each open and scroll. Check long labels, empty lists and dialog buttons.
- [ ] Confirm previous Gemini credential, history and saved personal records remain, without exposing the stored key. Test API only with your own key.
- [ ] Check rotation, larger system font size, TalkBack, light/dark system mode and app navigation/IME behavior. Check notification icon and scheduled reminder handling.
- [ ] Close/reopen app, confirm records persist and all controls still work.

## Verification scope

All app Kotlin/Compose sources were compiled against Android and AndroidX libraries; 79 pure Kotlin JVM tests passed, including five new WeekAgenda tests. APK package/signature/alignment and archive integrity are verified. These do not substitute for installation, rendered screenshots, device UX checks, instrumentation tests, live cloud/speech tests or production release certification. No real device or emulator is available in the build environment. Mark items only after testing them on the phone.
