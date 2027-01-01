# Baloch Jarvis — system design and device test guide

> System-wide voice was introduced in 0.3.0. Version 0.3.1 retains the same Jarvis package and signing certificate, adds encrypted API-key persistence, and can be installed over 0.3.0. Version 0.3.2 preserves these controls and adds one-tap typed text submission. See SECURE-API-KEY.md for details.

## Setup on Samsung Galaxy A16

1. Install the provided debug APK using ADB. It has a distinct package ID to retain the previously installed assistant and its data. It does not share that data. Do not uninstall the earlier edition.
2. Open Baloch Jarvis → Agent → System-wide voice → Enable. Choose **Enable voice navigation**.
3. In Android Settings → Accessibility → Installed apps, select Baloch Jarvis voice navigation and enable it. Android may restrict accessibility settings for sideloaded apps; if the device offers **Allow restricted settings** in the app-information menu, only approve it after reviewing and trusting the app. If the device refuses, stop setup; there is no ADB workaround in this product.
4. Return to Agent, tap Start and choose Start system-wide voice. Grant microphone and notifications. The persistent notification shows the session is active and includes Stop. Do not leave another speech assistant recording at the same time.
5. Speak an instruction, wait for its response, and then speak the next command. It is a turn-based loop rather than simultaneous full-duplex conversation; do not talk over the spoken reply.
6. Say “stop listening”, tap Stop, lock the phone, or use the notification's Stop action when finished. Session duration is capped at 30 minutes; recognition errors, silence, or Android service restrictions can end it sooner. It does not auto-start on reboot or use a wake word.

## Practical commands

| Voice command | Expected result |
| --- | --- |
| Open Google and search for coding | Opens a Google query in an available browser |
| Open YouTube | Launches YouTube or its website while voice stays active |
| Search YouTube for Python tutorials | Opens YouTube search |
| Go back | Android Back action |
| Go home / close current app | Android Home, not force-stop |
| Return to assistant | Brings Jarvis activity to front |
| Open recent apps | Android Recents |
| Close all apps | Asks for confirmation; then looks for Samsung/launcher Close all |
| Close all tabs | Asks for confirmation; tries browser-specific accessible tab controls |
| Open notifications | Notification shade |
| Open quick settings | Quick settings panel; protected toggles remain manual |
| Scroll down / swipe left | Bounded gesture on an eligible screen |
| Tap Library | Clicks a unique, visible accessible label |
| Type Hello world | Replaces text in a focused, ordinary editable field; does not send |
| Tap Send | Requires confirmation and matching window scope; may be refused |
| Set volume to 30 percent | Adjusts media volume |
| Turn on flashlight | Uses camera torch API if device and permissions allow |
| Open Wi-Fi settings | Opens settings; Android may require manual changes |
| Show today / read tasks | Reads up to ten pending tasks |
| Show projects | Reads up to ten recent projects |
| Remember Client prefers morning meetings | Proposes a memory; confirm to save |
| Recall client | Reads up to five matching memories |
| Read notifications | Local per-app notification counts, if access is granted |
| Remind me to review leads tomorrow at 09:00 | Proposes reminder; confirm to save |
| Help / stop listening | Command guide / ends voice session |

Not all Android apps expose accessible controls. Exact labels, locale, browser version, launcher version, ambiguous controls, restricted pages, audio focus and Samsung battery policy can all change behavior. “Close all apps” clears recent tasks when supported; it does not stop arbitrary processes or erase apps. “Close all tabs” is limited to supported browser packages and may leave a browser confirmation open. User can cancel; a confirmation expires in 20 seconds. No arbitrary AI-generated actions, passwords, payment/permission approval, or lock-screen control. Use the official device UI for protected settings, purchases and security operations.

## Components and data flow

```
Agent UI (Compose) ── user consent, permissions, visible service start
       │                               │
       ├── AgentViewModel              ▼
       │   ├── OfflineAgent       JarvisVoiceService (microphone FGS)
       │   └── Gemini HTTPS       ├── VoiceSession (SpeechRecognizer → TTS)
       │       (optional chat)    └── JarvisCommandDispatcher
       │                               ├── SystemCommands / ConfirmationGate
       │                               ├── DeviceCommands / PlanPolicy
       │                               ├── AccessibilityService + PhoneTools
       └─────────── Store ◄─────────────└── bounded local DB read/write (IO)
                        └── AlarmManager reminders
NotificationMonitor ── in-memory grouped counts (explicit listener access)
```

The Android speech provider may use network speech recognition. Local routing and device controls do not send screen content or personal memory to Gemini. Gemini chat is a separate opt-in mode with no direct access to Accessibility; the model can only propose validated, reviewable actions in the app. The UI and voice service share observable session and data-revision state, not audio streams. The foreground service owns the microphone lifecycle, starts from a visible activity, is non-sticky, and shuts down resources. The accessibility service does not record or traverse screens on events; it inspects the current window only for an explicit supported command. No screen captures or screen-content logging.

## Engineering decisions

- Layered design: pure Kotlin domain rules, repository/platform adapters, Compose presentation. Typed sealed command variants rather than running natural-language strings as code.
- Local-first routing: normalized exact aliases in a hash map (average constant-time lookup after normalization), bounded command length and precompiled primary patterns. No cloud round trip for app launches and navigation.
- Breadth-first search of accessible nodes capped at 400 nodes, with at most 12 candidates and a maximum parent depth of five. O(min(N,400)) traversal time and memory, excluding Android IPC cost. Refuses ambiguous matches; ordinary text setting requires one focused editable field. Explicit gestures have a timeout.
- Sequential command execution, no concurrent recognition and TTS, structured coroutine scope and cancellation, a single in-flight job with an eight-second deadline. Recognition and speech have watchdogs, bounded retry, and resource release. This reduces repeated commands and feedback loops rather than promising uninterrupted streaming.
- SQLite local persistence with WAL, existing kind/due indexes and parameterized bounded queries. Local voice storage work runs on Dispatchers.IO. Memory substring search remains linear in matching dataset size; full text indexing, UI pagination and profiling are future work.
- Destructive/bulk actions are staged, scoped to the expected window when needed, time-limited and consumed exactly once. Access to sensitive controls is restricted; permission/lock-screen security remains Android's responsibility.
- Compose LazyColumn for lists; state flows for service status and data changes. No constant screen polling or network polling.
- Single-user design, not a multi-tenant server. Large datasets and concurrent production traffic have not been benchmarked. The architecture favors bounded local resource use, but runtime latency, power and memory must be measured on the A16.

## Verification and next steps

The original 27 pure Kotlin unit tests cover existing planner/device logic and new navigation, confirmation, timeout, scoped confirmation, protected labels, dictation and single-command parsing. APK is a debug build; use the provided Gradle wrapper for regular development. The supplied binary was compiled using Android SDK 35 command-line tooling with Kotlin 1.9.24 and Compose compiler 1.5.14; the canonical Gradle project uses Kotlin 2.0.21. No physical-device UI or audio tests were performed here.

Test while connected (no private notifications or sensitive pages):
- Start global voice. Say “open Google and search for coding”; wait, then “open YouTube”; wait, then “go back” and “return to assistant.” Check microphone notification stays visible.
- Open two disposable browser tabs; say “close all tabs”, then “cancel” and verify nothing closes. Repeat and confirm if the browser's accessible labels are supported.
- Open Recents and request clear all; confirm. Check system voice remains active, or restart if Samsung terminates it.
- Say “open Google”, “scroll down”; use a harmless text field to test dictation. Test ambiguity handling and cancel.
- Lock the phone and verify the session stops. Disable Accessibility and verify it stops. Test microphone denial and network failure.
- Save a task or memory in system voice and verify the app UI reloads, then test reminder notifications.
- Observe logs without sharing sensitive data: `adb logcat -s AndroidRuntime`. Profile `adb shell dumpsys meminfo com.balochcoder.assistant.jarvis`, `adb shell dumpsys cpuinfo`, Android Studio Profiler and battery usage under an explicit 15-minute scripted command session. Measure cold app launch, p50/p95 turn latency and failures; do not infer performance from static complexity alone.

Future: stable user-controlled signing, export/import and migration, instrumentation/device tests, localized accessible labels, reliable per-browser adapters, broader opt-in intents, interruption-aware streaming speech, and profiling before optimizing. Android does not permit any ordinary app to guarantee complete system control.
