# Jarvis 1.0.0 personal preview — consolidated roadmap

This release upgrades the existing Jarvis package in place. It implements a bounded version of each roadmap theme; it is not a production-certified autonomous OS controller. Install with `adb install -r BalochJarvis-v1.0.0-debug.apk` while the phone is unlocked and USB debugging is authorized. Do not uninstall. The existing app-private SQLite workspace, routine store, signing certificate, and Gemini credential store are unchanged.

## Feature walkthrough

### 1. Screen understanding and context-aware navigation

1. More → Settings → Screen understanding. The feature is off until you turn it on. Enable Jarvis in Android Accessibility if not already enabled.
2. Start system-wide voice or Hey Jarvis mode. Switch to YouTube or another ordinary app. Say “read screen” (with wake phrase if enabled).
3. Jarvis enumerates up to 12 unique visible clickable labels and the app name, excluding password/editable nodes and common sensitive labels. A “tap option 2” command stages the choice, then say “confirm” to execute.
4. Jarvis checks screen scope and exact list freshness again; an expired or changed screen requires a new inspection. No continuous event collection, screenshot capture, model-based UI automation or screen upload. It deliberately rejects protected, own-app, complex/truncated or unavailable screens. Accessibility trees are provided by the OS/app and may omit or mislabel controls; content sensitivity heuristics are not exhaustive. Do not use this feature on confidential or financial screens. Recognition and synthesized speech are provided by Android.

### 2. Persistent conversation and memory retrieval

- Latest 100 in-app messages persist by default in a separate AES-256-GCM authenticated archive with a separate non-exportable Android Keystore key. Writes run asynchronously as bounded atomic snapshots. A sudden process kill can lose the newest unsaved turn. Normal close/reopen should restore saved history. If the archive key is unavailable, no plaintext fallback is made; clear it manually to recover.
- More → Settings → Save conversation disables retention and requests deletion of the saved archive; Clear assistant conversation removes local chat and current cloud context. Explicit note/project/task records remain. If deletion fails, Jarvis reports an error. Cloud provider data is not deleted by clearing local chat.
- Say “recall Python DSA” or search in Memory to retrieve related notes with term overlap and title/exact-match boost, recency tie-breaking, and bounded top-k results. This is lexical retrieval, not a vector database or a remote embedding service.
- Ordinary Gemini chat includes only the prompt and up to six current-session cloud turns. Restored local chat is not automatically uploaded. Deliberately submit “ask with memory: What should I study next in Python?” to include up to 3 relevant saved notes, capped at 700 characters each. Known secret-related notes are filtered, but the filter cannot identify all private information. Use normal chat for questions that shouldn't include notes. Gemini may return a plan; local plan validation and explicit action approval remain in place. System voice navigation does not send its transcripts or screen context to Gemini.
- Calendar details remain in the local Developer agenda; system voice can read them out on request.

### 3. Default Android assistant and activation

- More → Settings → Set as default assistant requests the role via Android's role dialog if available. Alternately choose the digital assistant in Android default-app settings. This uses ACTION_ASSIST; hardware gestures and Samsung role availability are device-specific. Incoming assist extras are ignored. Selecting the role requires the user's explicit permission.
- Edit the Quick Settings panel and add “Jarvis voice”. Tapping opens the visible chooser (or stops an active session). Home screen pinned shortcut also works.
- Blue button → Start Hey Jarvis mode. Foreground session is limited to ten minutes, or ends early on lock, screen-off, provider failures, silence or Stop. Ordinary system-wide speech has a 30-minute limit. On-device recognition is preferred for wake mode when supported. This is a wake gate over Android speech recognition, not a dedicated always-on, DSP or biometric voice unlock mechanism. Assistant role and shortcuts do not start the microphone silently.

### 4. Daily plan and proactive assistance

- Today shows overdue, due today, and unscheduled task/reminder/follow-up counts, plus top three priorities. Use task/follow-up creation to assign optional deadlines.
- Select Plan around calendar to grant read access and generate suggested learning blocks using today's calendar times. Calendar data is read only on request. Blocks avoid merged overlapping events, use 08:00–22:00 local window, cap each block at an hour and allocate 210 min web development + 90 min Python DSA with five-minute breaks when time permits. Unallocated time is shown. If 30 events are returned, no conflict-free suggestion is claimed from the bounded agenda. Suggestions are not calendar writes and do not include unspecified commitments, travel or actual availability outside visible calendar events. Refresh when commitments change.
- Toggle Daily briefing and choose local time (default 08:00). Grant notifications. Approximate alarm schedules next local occurrence, reschedules on boot, time/timezone change or package replacement. It posts only generic task counts; no task titles or cloud advice in the proactive notification. Android can delay alerts in Doze, when force-stopped or when notifications are disabled. Disable at any time.

### 5. Developer integrations

- More → Developer → Save & check repository with `asimbaloch7/bsc-elibrary`, `asimbaloch7/dialysis-desk` or another public owner/repo. Default repository is the user's BSC e-library; can be changed.
- HTTPS GitHub GET /repos/{owner}/{repo} reads description, default branch, stars, forks, open issues/pull request count, updated date. Manual refresh, bounded response, no redirects or credentials. Public requests are rate-limited; private/renamed repos can fail. Buttons open the repository, issue tracker, pull requests, and Actions in the user's browser/GitHub app; no commits, deployments or PR mutations are performed by Jarvis.
- More → Developer → Allow calendar access or Refresh agenda. Optional READ_CALENDAR permission; today's visible instances only (max 30), no attendee or write permission. Revoke in Android Settings if desired.
- Create calendar event in developer workspace, or use “calendar event Kotlin study tomorrow at 10:00 for 30 minutes”. Review and save through Android's external editor; Jarvis cannot assert an event was saved.
- Voice examples: “github status asimbaloch7/dialysis-desk”, “show calendar agenda”, “plan today”, “run developer workspace”. Existing routines remain available.

## Architecture and engineering

- Domain layer: pure validated commands, relevance ranking using bounded heap (O(n log k) scoring after tokenization), calendar interval merge and greedy focus allocation, plan prioritization, screen snapshot freshness policy, chat retention bounds; independent JVM tests.
- Data layer: original SQLite schema preserved, separate encrypted AtomicFile chat archive with randomized AES-GCM nonce and AAD binding; independent key from Gemini credential; bounded TLS-only GitHub client without redirect; app-private preferences. New features do not require schema-destructive migration. Existing entries are OS app-private, not separately database-encrypted.
- Platform: optional accessibility and calendar permissions; explicit user-selected role and Quick Settings tile; scheduled non-exact notification, native calendar editor. All actual OS interactions remain Android-limited. No unlocking, root privilege, hidden microphone, automatic permission granting, automated messaging, account credential scraping or arbitrary model-executed shell.
- UI: existing Compose architecture, memory search debounced and moved off main thread, archive writes serialized on IO and coalesced, network and calendar queries off main thread, state-backed controls. No measured memory, battery, latency or concurrency benchmark; 5-hour recommendation and local scheduling window are defaults chosen for the user's learning goals.
- Verification: unit tests include prior regression coverage plus memory ranking, focus window conflicts, timer planning, repo validation, calendar syntax, screenshot-free screen selection policy, chat caps and authenticated ciphertext tamper/wrong-key rejection. AndroidKeyStore and UI require physical-device verification.

## Device acceptance checklist

1. Install in place; ensure previously saved key, task, project, memory and routines remain.
2. Send one typed Gemini question; close the app normally, reopen; verify saved chat. Remove history, close/reopen, verify clear. Disable and re-enable history.
3. Recall saved notes and test “ask with memory:” only with nonconfidential examples. Verify ordinary local commands still work without network. Check API model remains saved.
4. Enable screen understanding; inspect an ordinary app; activate a numbered control after voice confirmation. Change screen before confirmation; verify refusal. Test lock, permissions, password page, duplicate controls and Stop.
5. Test default assistant selection and Quick Settings tile. Verify role does not silently start microphone. Test wake prefix, app switching, silence/lock, Stop and expiry.
6. Add due task, reminder or follow-up; check priority ordering. Toggle briefing, customize its time, reboot and confirm approximate notification. Test notifications disabled.
7. Grant calendar read, verify visible events and non-overlapping focus blocks. Open an event draft then cancel, verify no event written. Revoke permission and refresh.
8. Fetch a known public repo; test nonexistent/private repo or offline device; open repository/Issues/PR/Actions links.
9. Verify old routines, content, client follow-ups, notification summaries and single tap Send still work.

No physical-device/emulator, live account, live speech, reminder delivery, release-signing, instrumentation, high-load or battery endurance test was executed here. Use the debug APK for device acceptance first. Production release still requires real OEM-device matrix, instrumentation/permission lifecycle tests, security review, release signing and monitoring.
