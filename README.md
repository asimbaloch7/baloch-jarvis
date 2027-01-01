# Baloch Jarvis 1.5.0 — wake-phrase reliability test

A native, personal Android voice-control and productivity assistant for managing daily tasks, learning, projects, reminders, memories and client drafts. This consolidated personal preview implements the roadmap capabilities at bounded MVP scope, not a production-certified autonomous device controller.

**Target device:** Samsung Galaxy A16 (SM-A166E), Android 16. Minimum supported Android API: 28. Compile/target SDK: 35. Kotlin 2.0.21, Jetpack Compose/Material 3, Android Gradle Plugin 8.7.3, Gradle 8.10.2, Java 17-compatible source/bytecode.

## Wake Test edition (v1.5.0)

This update adds a separate, opt-in test package `com.balochcoder.assistant.jarvis.waketest` (label **Jarvis Wake Test**). It can be installed alongside v1.4.0 without touching the original data. The original signing key is unavailable; do not uninstall the original. The test package has independent storage, permissions and a different signer. See [Wake Test guide](docs/WAKE-TEST-GUIDE.md) for installation, the wake acknowledgement and recognition recovery changes, and the Galaxy A16 acceptance checklist.
 
The normal build remains package `com.balochcoder.assistant.jarvis`; use `-PjarvisTestEdition=true` to build the side-by-side edition. Prior package, signer, and install instructions below describe historical releases. 

## Install or build on Windows

1. Install Android Studio and use SDK Manager to install Android SDK Platform 35, Android SDK Build-Tools 35 and Platform-Tools. Select the bundled JDK (or a compatible JDK 17/21) in Android Studio. Open the extracted **BalochAssistant** project folder. Let Gradle sync; first build requires internet access to the official Maven repositories.
2. Connect your phone via USB, unlock it, confirm USB debugging authorization and run `adb devices`. If the device is unauthorized, accept the RSA prompt.
3. In Android Studio Terminal or PowerShell in the project directory:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.balochcoder.assistant.jarvis/com.balochcoder.assistant.MainActivity
```

Alternatively, with Android Studio and SDK installed, run `powershell -ExecutionPolicy Bypass -File .\build-install.ps1 -Install` from the project directory. This one-process execution policy setting enables the supplied local script; inspect the script first. Omit `-Install` to build only.

If Android Studio did not generate `local.properties`, create it with `sdk.dir=C:/Users/YOUR_USERNAME/AppData/Local/Android/Sdk` (adjust to your SDK path). Do not commit this file.

If a ready-built APK is supplied, you can instead install it directly: `adb install -r .\BalochJarvis-v1.4.0-rc.apk`. Debug signing is for personal testing. Android requires the same application ID AND signing certificate for in-place updates; an APK built by another debug signer cannot replace your existing build. Uninstalling removes local data. Keep your own release signing key safely for durable future releases.

Once installed successfully, disconnect USB. The app and its locally saved data work without ADB. You may disable USB debugging after installation.

## Historical v1.4 build and verification status

The supplied APK is a release-candidate build produced from this source using the official Android SDK command-line tools (AAPT2, D8, zipalign, apksigner), the Kotlin 1.9.24 compiler with Compose compiler 1.5.14, and the AndroidX runtime dependencies resolved from the official Google and Maven Central repositories. The supplied binary uses the direct SDK build route; the included normal Gradle project uses Kotlin 2.0.21 and its Compose plugin for subsequent local builds. This means the two build routes are not byte-for-byte identical. No release signing key or personal API key is shipped. The candidate is signed with the existing project-specific debug certificate to preserve installation identity, but its application manifest is non-debuggable and D8 uses release mode. Android manifest, ZIP integrity, and signature are checked. See docs/BUILD-VERIFICATION.md for current JVM tests and build verification. App source including Compose screens compiled against actual Android and AndroidX libraries. No physical-device installation, UI screenshot, reminder delivery, or live Gemini request was tested here. The package is a hardened personal release candidate, not a certified production deployment. Read the migration and security checklist before trusting it with important information.

## What's new in v1.4.0 — context-aware app navigation

- Resolve installed launcher labels and known package aliases, including "Face Book", Facebook Lite, "Whats App", WhatsApp Messenger/Business, YouTube and Instagram. Ambiguous/uninstalled generic app labels are rejected.
- Open an app and perform a bounded local scroll/search chain without extra confirmation for explicit low-risk commands ("open Facebook and scroll down"). Wait for the requested application package before the next context-dependent operation. Scroll up again or scroll down twice; up to four steps per request.
- WhatsApp-style search: recognize search IDs such as menuitem_search, modern search-pill hints such as "Ask Meta AI or search", nested SearchView editors, and the nearest clickable parent of an explicit search control. Focus a verified editor if needed. Treat the focused application as the active window while its keyboard is visible. Do not type into chat composers, select contacts or send messages.
- Scroll using native accessibility scroll actions first, selecting a visible main scroll container. On ordinary complete surfaces only, fall back to a single scoped swipe. Wider but bounded inspection skips unrelated data-sensitive subtrees without reading their contents; refuses protected/password surfaces and ambiguous controls.
- Explicit search-only commands ("tap search", "open search in WhatsApp") execute locally. Other user-named navigation labels can use the validated SELECT capability in a multi-step or Gemini-generated plan with confirmation and app scope checks. Cloud planning still never receives screen data; opt-in and confirmation retained.
- Same app ID, signer and encrypted storage schema. Version code 11, no new Android permission. Interactive-window accessibility flag supports verified keyboard transitions, never background window traversal. No physical-device validation yet; follow [context-aware navigation acceptance checklist](docs/CONTEXT-VOICE-GUIDE.md).

## What's new in v1.3.0 — dynamic system voice

- Natural phrasing interpreted locally first: get out from Google, come back to Jarvis, switch over to YouTube, find Asim in WhatsApp, open WhatsApp and search for Asim, search here for Asim.
- Named app search resolves one installed launcher package, waits for its active window, then locates a uniquely identifiable accessibility search button or editor. It enters query text only into a verified search field, not a generic focused editor or chat composer. It never sends a message, clicks a result, or pretends search results were found.
- Safe navigation and search plans with at most four actions execute sequentially; composed plans are previewed and confirmed, stop on failure, and are not retried automatically.
- Optional **Dynamic voice with Gemini** switch under More → Settings → AI connection. Unmatched eligible spoken commands may be sent to Gemini (only the utterance, not screen contents, app catalog, conversation history, memory or notifications). Structured model proposals must pass capability, field, length, literal app/search grounding and scope checks and receive user confirmation. Disable at any time; off by default.
- Enable Screen understanding in Settings for in-app search; existing Accessibility and microphone permissions are required. Supports available accessible controls, not arbitrary Android apps or actions. Search may be unsupported on a specific app/version/language; live WhatsApp and Samsung acceptance remain required.
- Same app ID and signer, version code 10. No database or encrypted API-key schema changes. See [Dynamic voice guide](docs/DYNAMIC-VOICE-GUIDE.md).

## What's new in v1.2.0 (security and release candidate)

- Non-debuggable build, same application ID and signing certificate as v1.1.0, version code 9. Release-mode D8; no embedded API key, signing key, or external analytics. Existing signer is a project-specific debug certificate and is retained for in-place updates. It is not a user-owned production signing setup.
- An explicit **Enable Gemini** switch is off after upgrade. It does not remove the encrypted API key. Disable it any time to cancel pending Gemini work and clear recent cloud context. Previously submitted requests cannot be revoked.
- Authenticated AES-GCM encryption of task, memory, project, reminder and draft text and a separate encrypted routine catalog. v1-to-v2 transaction preserves original IDs, kind, deadlines, completion and creation time; fails closed on encryption errors. No destructive migration, clear-on-error, or automatic missing-key replacement. The SQLite metadata remains plaintext within the OS's app sandbox. Historical plaintext may remain in storage remnants. User-owned encrypted backup/restore is not yet implemented; do not uninstall or clear app data.
- Screen privacy defaults on (FLAG_SECURE); the key dialog is always secure. Android 12+ app overlay suppression, cleartext blocked, system CA trust, backup and device-transfer exclusions. Screen privacy can be toggled in Settings. These are defense-in-depth, not an absolute guarantee against privileged malware or physical compromise.
- Across-app voice requires visible notifications, microphone permission, Accessibility and an unlocked phone; checks permission/lock continuously and before recognition/dispatch. Generic taps and dictation now require explicit confirmation scoped to the current screen. Jarvis's own settings and known protected screens are not accessible through generic cross-app taps/dictation. On-device speech recognition preferred where available; Android speech/TTS provider can use the network.
- Cloud response size/time limits, no redirects, cancellation-aware I/O, safe user-facing errors, model action allowlist, expiring action approvals. Notification bursts are coalesced; future alarms rescheduled on reboot or package update; past missed reminders stay overdue instead of creating a notification burst.
- 94 JVM tests passed. Four Android instrumentation tests are included for storage migration, rollback, new encrypted rows and routine migration, but have not run here. Device validation, live API, actual Android Keystore, lint/CI, battery and vulnerability review are required before claiming production readiness.

Read `docs/PRODUCTION-READINESS.md` and `docs/BUILD-VERIFICATION.md` before installing.

## What's new in v1.1.0 — Orbit UI

- Original charcoal, amber and cream visual system with a native orbital emblem, bespoke vector icons, readable typography and consistent card shapes. The design is inspired by broad qualities of your reference images, not a reproduction of their exact interface, illustrations, or branding.
- Custom five-destination dock: Today, Projects, Agent (center), Memory, More. The header settings shortcut opens More → Settings. More contains Inbox, Drafts, Routines, Developer, and Settings.
- Today now shows real open/completed task and reminder counts, a selectable seven-day deadline preview (local tasks, reminders and follow-ups), and shortcuts for new tasks, reminders and the Agent. It does not fabricate a streak or import all device calendar events into the week preview. The existing optional calendar-aware focus planner is separate.
- Refreshed chat bubbles, prompt chips, compact Send control and amber voice control, with the composer sized independently of the keyboard. Voice modes and approval policies are unchanged.
- Projects have task completion bars; Memory has a local saved-note count and the existing ranked search. Tool sections, draft cards, entry dialogs, and settings share the new theme.
- No changes to the database schema, saved API-key storage, permission model, agent routing, Gemini requests, or voice navigation logic. The notification icon and launcher icon are visual changes only. Same application ID and debug signer; use an in-place update.
- Five new pure Kotlin calendar-projection tests; 79 JVM tests passed. See the [UI test checklist](docs/JARVIS-1.1-UI-CHECKLIST.md) for the real-device verification still required.

## What's new in v1.0.0 (consolidated roadmap)

- Screen controls: Settings → Screen understanding (opt in), start system-wide voice, switch to an ordinary app, say “read screen”, then “tap option 1” and “confirm”. Jarvis inspects bounded accessible labels, not screenshots; selection requires a fresh matching window and labels. Some screens and apps expose no usable controls.
- Encrypted chat history: latest 100 messages in a separate authenticated AES-GCM archive with separate Android Keystore key; Settings allows opt out or clear. Restored chat is not automatically sent to the cloud. Explicitly use “ask with memory: [question]” to send up to three relevant saved notes with your Gemini request; normal chat does not include saved notes. `recall` and Memory search use ranked keyword relevance. Do not store secrets in notes.
- Default assistant and faster activation: More → Settings → Set as default assistant requests Android's assistant role where available, using ACTION_ASSIST. Add Jarvis voice tile in Quick Settings edit menu or use the existing launcher voice shortcut. Each opens the visible voice-mode chooser; neither starts an unseen microphone. Existing wake-phrase sessions remain limited to ten minutes or earlier interruption.
- Daily plan: priorities ordered by overdue, today and unscheduled. Tasks and follow-ups can have deadlines. Today → Plan around calendar suggests study blocks around the returned visible events using the user's five-hour target, 08:00–22:00 local planning window, up to 60-minute chunks and a five-minute break between chunks when space permits. User can opt into approximate daily briefing alerts at a chosen time (08:00 default).
- Developer workspace: More → Developer shows public GitHub repo metadata via read-only HTTPS and opens repository, issues, pull requests and Actions links. Optional read-only calendar permission for today's agenda (up to 30 visible events); calendar event drafts open the native editor, where the user reviews and saves. No calendar write permission or GitHub write token.
- Engineering: bounded retrieval with top-k heap, debounced off-main-thread memory search, typed parsers, bounded HTTPS response, explicit scope and freshness checks, authenticated chat archive, same application ID and signer. See `docs/JARVIS-1.0-GUIDE.md` for instructions, boundaries and verification.
- v1.0.0 is a debug preview (version code 7). A production release, device instrumentation tests, measured battery/load performance, private GitHub authorization, screenshot/vision reasoning, semantic embeddings and always-on hotword support remain outside this build.

## What was new in v0.4.0

- More → Routines provides built-in and locally saved multi-step workflows, with create, edit and delete for custom routines. Run a named routine or chain up to five supported steps with “then”. Preview every step and approve once before execution. The local engine stops on the first reported failure, does not retry side effects, and reports how many steps completed.
- Voice button → Start Hey Jarvis mode starts an explicit, visible microphone session. Say “Hey Jarvis, run learning session” and then “Hey Jarvis, confirm”. This session prefers on-device speech recognition where available; otherwise the configured Android recognition provider may use the network. It ends on lock/screen-off, Stop, recognition failure, inactivity or at ten minutes. It is not always-on hotword detection or speaker authentication.
- Built-in workflows: Learning session (25-minute approximate reminder, 35% media volume, Python DSA YouTube search), Daily planning, Developer workspace. Requires user-enabled Accessibility for routine execution, and notification permission for reminders.
- Version code 6 was used for v0.4.0; version code 7 for v1.0.0. Both retain the same application ID and signing key. Existing stored entries and encrypted Gemini key should survive an in-place update. Use `adb install -r`, do not uninstall.
- See `docs/ROUTINES-AND-WAKE-PHRASE.md` and `docs/BUILD-VERIFICATION.md`.

## What was new in v0.3.2

- One-tap typed chat submission through either the Send icon or keyboard Send. The separate "Send to Gemini?" prompt is removed; the user's tap authorizes that message if Gemini is configured and needed. Local routing happens first; up to six recent cloud turns are sent only when calling Gemini. The composer and Settings explain the cloud route.
- The existing approval dialog for assistant-proposed actions, destructive navigation confirmations, voice-mode consent, encrypted API-key handling and duplicate-submission guards remain intact.
- Version code 5; the same Jarvis package ID and signing certificate as 0.3.1 allow an in-place update. Do not uninstall, as that would remove the saved key and local data.

### Secure API-key storage (introduced in v0.3.1)

- Encrypted persistent Gemini API key, protected by AES-256-GCM and Android Keystore.
- Settings displays credential status only, with Add, Replace and Remove API key controls. The entry dialog is masked and blocks ordinary screenshots; the existing stored key is never displayed.
- The key is decrypted transiently to validate the record at startup and authenticate approved cloud requests; it is not retained in the ViewModel or chat history. The encrypted record persists across normal restarts and same-signature updates. Clear app data or uninstalling removes it; if the Keystore becomes unavailable, the key must be entered again.
- Version code 4, same Jarvis package ID and same signing certificate as v0.3.0. Install with `adb install -r`; do not uninstall first. The original older Baloch Assistant (not Jarvis) is still a separate app.
- See `docs/SECURE-API-KEY.md` for setup, security boundaries and device testing.

### System-wide voice (introduced in v0.3.0)

System-wide voice sessions continue when switching between apps. User-enabled Android Accessibility supports global Back, Home, Recents, notification shade, quick settings, exact-label taps, scroll gestures, and text dictation. Close all recent apps and browser tabs are best-effort, explicitly confirmed actions. Jarvis has a new application ID (`com.balochcoder.assistant.jarvis`) and debug signing certificate because the earlier hosted build's signing key is unavailable. The earlier Baloch Assistant remains separate. v0.4.0 is an in-place upgrade of the Jarvis 0.3.x releases if the signing certificate matches; its existing entries are retained. Enter the optional key once in v0.3.1 to persist it. See `docs/JARVIS-SYSTEM-DESIGN.md` for setup, limits and verification.

## Quick start

- Today: create tasks and time-based reminders; complete or delete items. Grant notification permission to get alerts.
- Agent: enter or dictate a command, verify transcription, then Run local or send a broader question to Gemini. Review all proposed state-changing actions.
- Projects: create projects and attach tasks; mark progress.
- Memory: save and search personal notes on device; recall saved notes via command.
- More → Inbox: explicitly grant notification listener access, if permitted by the OS. Overview is local metadata only (active notifications by app and priority category), not a summary of private message text. If Android/Samsung restricts a sideloaded app, use the device's official permission UI only if you trust the app. You can leave access disabled.
- More → Drafts: create editable content and client follow-up templates, mark follow-ups complete, review and manually share a draft with an app of your choice. Nothing is sent automatically.
- More → Settings: supported Android setting and application launches; optional Gemini API key and model ID.

### Command examples (offline)

```
task Review today's DSA challenge
new project Waha Green
remember Client prefers a morning meeting
recall client
show memory
remind me to review Baloch Coder leads tomorrow at 09:00
open Settings
open Calculator
draft reel How AI models work
follow up Waha Green
show today
```

Offline commands are deterministic, not an embedded generative language model. The assistant asks for approval for state-changing plans; direct explicit device commands run automatically. Android speech recognition may need an internet connection, depending on the speech provider. The voice button offers chat voice (stops on leaving the app) and system voice (continues across apps with a visible foreground notification). System voice requires Accessibility, microphone, and notification access; it ends on screen-off, inactivity, permission or service loss, or the 30-minute limit. Optional Hey Jarvis wake-phrase mode is limited to a visible microphone session (up to 10 minutes). No permanent always-listening hotword. See `docs/JARVIS-SYSTEM-DESIGN.md`.

### Optional cloud mode

Gemini is off by default after this update. Your existing saved key stays hidden and encrypted; turn on Enable Gemini in Settings when you want cloud requests. Get a personal Gemini API key through Google AI Studio; availability, models, and quota/pricing depend on your account. Use More → Settings → Add API key and Save securely. The key is stored in app-private encrypted preferences using AES-256-GCM and an Android Keystore key, and decrypted transiently for HTTPS requests. It is not embedded in the APK, logged or displayed after saving. Normal process death and restarts do not remove it. Clear app data, uninstall or a lost Keystore key require re-entry. Default model is gemini-3.5-flash-lite; adjust the model ID if necessary. For typed chat, pressing Send authorizes submission to Gemini when needed, including up to six recent cloud turns. Starting Gemini voice mode still requires session consent. The provider's own data terms apply; avoid entering confidential client details or secrets. App data, notifications, and memory are NOT automatically added to requests. The cloud model returns a structured proposed action; the app validates and displays it before execution. A subscription to a chatbot is not necessarily an API entitlement. No external request is necessary for local commands.

## Architecture

```
Compose UI -> AndroidViewModel -> domain Plan / Tool / PlanPolicy
                      |                 ^
                      +-> OfflineAgent -+
                      +-> Gemini HTTPS -+ (optional / consent)
                      +-> EntryRepository / SQLiteOpenHelper
                      +-> Android platform adapters (AlarmManager, Intents)
NotificationListenerService -> in-memory metadata summaries -> UI
```

- `domain`: pure Kotlin entities, structured tool plans, offline command interpretation, time parsing, draft generators and policy validation.
- `data`: repository contract and SQLite persistence, optional cloud planner. Schema v2 encrypts text and includes a transactional v1 migration; future updates must add explicit migrations.
- `platform`: reversible public Android APIs, reminder scheduling and boot rescheduling, notification listener metadata aggregation, app-launch and share intents.
- `ui`: Compose presentation and ViewModel state, no networking in composables. SQLite and network work runs off the main thread.
- `app/src/test`: JVM tests for parser, time handling, action policy, draft behavior.

No root, shell-command tool, screen/password bypass, device administrator, background screen capture, auto-messaging or permission bypass. All actions remain within Android's app sandbox and standard permissions. Task/memory/project/draft text is encrypted with AES-GCM and a separate Android Keystore key in the private SQLite database as of v1.2.0. Dates, type, completion state and row IDs stay as local metadata. Custom routines also use a separate encrypted envelope. Backup and device-transfer rules exclude app data. Older plaintext remnants may exist on storage; do not store passwords or payment credentials. The latest 100 in-app conversation messages can persist in an encrypted archive (Settings → Save conversation). Notification aggregates and system-wide voice transcripts remain transient. Project-task association in this MVP uses project names; avoid duplicate names. No account synchronization, encrypted export, general-purpose recurrence, private GitHub authentication, or arbitrary third-party tool execution yet. Public GitHub metadata, calendar agenda and reviewed calendar events are supported. Reminder scheduling is inexact and subject to OS battery restrictions, force-stop and notification settings. This design prioritizes a small, reviewable and safe agent.

## Manual smoke test (on Galaxy A16)

- Start without API key; run local task, project, memory/recall and reminder commands; cancel one proposed action and verify it did not save.
- Approve task, assign a task to a project, complete it, close/reopen app, verify data persists.
- Choose a reminder several minutes ahead, grant permission, turn screen off and wait; Android may delay approximate delivery. Check lock-screen privacy and cancel a pending reminder.
- Give notification access, receive a notification, verify only app/count/category appears; revoke access.
- Dictate a command and verify transcription before running it.
- Open Settings and Calculator; verify an invalid app is handled gracefully.
- Create and share a draft using the share sheet; cancel sharing. Mark a client follow-up complete.
- Optionally test the Gemini integration using your own key, verify one-tap chat, inspect a proposed action, cancel it, and clear the key if desired.

## Next engineering milestones

Stable project IDs with a Room migration, calendar/day scheduling and recurring reminders, encrypted export/import, proper dependency injection and instrumentation tests, permission lifecycle tests on real Samsung devices, a backend AI gateway with restricted per-user tokens, opt-in memory retrieval, clearly scoped additional tool adapters, and release signing/CI.

