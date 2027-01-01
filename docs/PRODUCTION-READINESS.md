# Jarvis 1.2.0: personal release candidate, security and acceptance gate

## Trust model and privacy

Jarvis uses Android's standard app sandbox and explicitly granted permissions. The intended threat model is a normal, up-to-date, non-rooted personal Android phone with a secure screen lock. An unlocked phone, malicious IME/accessibility provider, root or privileged malware, screen filming, provider-side processing, and physical compromise cannot be made harmless by this app. Do not store bank passwords, recovery phrases, OTPs, payment details, or sensitive client secrets in assistant messages or memory.

| Data | Handling |
| --- | --- |
| Gemini key | Existing authenticated encrypted record, separate Android Keystore AES key; never embedded, displayed, logged, or auto-uploaded. Sent in the API authentication header only for approved cloud use. |
| Planner, notes, projects, drafts, reminders | AES-GCM encrypted user-entered title/body/project, bound to stable row ID and kind; indexed local metadata (kind, ID, times and completion) remains plaintext inside sandbox. |
| Custom routines | Separate AES-GCM encrypted catalog; old catalog validated and upgraded on read. |
| Conversation | Existing separate authenticated archive, latest 100 bounded messages, opt-out and clear controls. Saved history is not automatically re-sent after restart. |
| Cloud context | Key alone is insufficient: Enable Gemini is off after upgrade. Explicit cloud messages and at most six current-session cloud turns; relevant notes only with explicit `ask with memory:`. An earlier AI response may reflect explicitly shared notes. Toggle off or clear chat to discard in-memory context. An already-sent request cannot be recalled from the provider. |
| Notifications | Local app/count/category aggregation; no message bodies or codes queried. Automatic aggregates are volatile. Explicit user-requested chat summaries can appear in encrypted conversation history. |
| Calendar/GitHub | Calendar is optional read-only, today's visible events; native editor requires user save. GitHub public metadata via HTTPS; no write tokens. |
| Speech | User-started, visible, bounded listening and optional TTS. On-device recognition preferred when available; Android speech and TTS providers may process information over the network. Gemini off does not stop explicit browser/GitHub requests or prevent third-party Android providers from using the network. |

## Security and performance controls

- The application is non-debuggable. Android backup and device-transfer rules exclude private data. Network Security Config allows only TLS with the platform system trust store; no cleartext or insecure retry. Model names are constrained, redirects disabled, response sizes and time budgets bounded, exceptions redacted.
- Explicitly allowed actions; no shell execution, root, arbitrary network locations, direct SMS/call sending, payment automation, password bypass, or auto-started microphone. The foreground microphone session stops when the device locks, access disappears, notifications are disabled, user stops, or timeout occurs. Check at command boundaries and periodically. All generic taps/dictation must be confirmed. Scope is package/window and fresh visible controls are checked; this is not proof of semantic safety for all third-party apps. Never use automated input on authentication, finance, permissions, payments, or private screens. Use manual controls for these.
- FLAG_SECURE on by default helps block ordinary screenshots and recents previews; the key dialog forces secure mode. Android 12+ overlay hiding helps with third-party overlays; not a comprehensive tamper or malware defense.
- Encrypt in a transactional, paged migration with failure rollback. Migration opens are serialized in the single app process. No destructive fallback on failed DB upgrade or Keystore error. SQLite secure-delete and best-effort WAL checkpoint reduce older plaintext remnants, but **do not guarantee forensic erasure**. No automatic replacement of encryption keys when existing encrypted data cannot be read. Encryption is not a backup.
- Notifications coalesce events to one refresh per interval during bursts; database, encryption and network work are on IO dispatcher; bounded responses and limited cloud concurrency protect the UI. Routine execution serialized with timeouts. No benchmark on Galaxy A16 was run.
- Android reminders are approximate. Future saved reminder alarms are rearmed after update/reboot; missed past reminders are visible as overdue rather than firing in a burst. Force-stop, disabled notification channels, battery management or OS limits can delay/prevent delivery. Not for critical alarms.

## Upgrade the existing personal installation (do not uninstall)

The supplied APK has the same application ID and signing certificate as v1.1.0. It is non-debuggable but uses the original project-specific debug certificate for compatibility. No signing key in the source download. A separately generated release key cannot simply replace that certificate without a supported signing-key rotation/migration; plan this with a private, user-controlled key and test it before distribution. Never copy a private key into GitHub or the APK.

1. Before installing, record your existing project count, memories, tasks, routines, and a non-sensitive test note; keep a separate copy of anything essential. There is no encrypted backup/restore feature yet. Do not rely on Jarvis as your sole data store.
2. Install with `adb install -r .\BalochJarvis-v1.2.0-rc.apk`. If the signature doesn't match, **stop**. Never uninstall to work around a mismatch. Once the v2 database is migrated, a downgrade to v1.1.0 is not supported.
3. Launch and open Settings → Privacy & reminders. Look for **Encrypted planner available**. If the storage check fails, tap Retry, restart once, and retain the app/data. Do not clear storage. Report the error.
4. Verify version and check older projects, reminders, chat history, notes, custom routines and completion state. Saved Gemini key should still show as saved; Gemini is off intentionally. Enable Gemini only if you want to send messages to Google; no second per-message send dialog.
5. After verification, USB may be disconnected; disable USB debugging when not needed and retain the APK digest and signing identity.

## Required on-device release gate

The candidate cannot be represented as production-certified without these checks. Use a Galaxy A16 or similar physical device for behavior, and a disposable Android emulator/test device for migration instrumentation. Never run destructive fixture or restore scenarios on personal data.

- [ ] ADB install succeeds in-place and `adb shell dumpsys package com.balochcoder.assistant.jarvis` shows expected version and no DEBUGGABLE in application flags. On the non-debuggable build, `adb shell run-as com.balochcoder.assistant.jarvis id` must reject it as not debuggable.
- [ ] Existing records and keys retained after first launch, force-close/reopen, and reboot (no reset or silent data loss). Test a new benign note/task/reminder/project/draft/routine; complete and delete it. Verify encrypted planner state. If storage fails, stop; retain the original local records.
- [ ] On disposable Android environment, run `./gradlew connectedDebugAndroidTest` (real Keystore, v1 fixture upgrade, v1 transaction failure and preserved rows, v2 insertion and routine migration). Normal Android Gradle build and lint must also pass: `./gradlew testDebugUnitTest lintRelease assembleRelease`.
- [ ] Screen privacy on: ordinary screenshot of main UI is blocked and recent-app snapshot obscured; toggle off only when needed; API key entry dialog remains protected. Screen privacy does not guarantee all capture paths are prevented.
- [ ] Cloud off: local commands work, question requiring Gemini does not leave app for Gemini; key remains saved after restart. Cloud on: one Send sends one request, including success, invalid model, offline, quota, TLS failure; switch off during request and verify no delayed action/answer. Never add the API key to a bug report.
- [ ] Exercise voice with permission denied, notification channel disabled, lock/screen-off, notification revoked, Stop, wake mode, and app switching. Ensure sessions stop and do not restart at boot. Verify direct app commands work while unlocked; generic tap and dictation require confirmation; protected screen is refused; old confirmation expires or is invalidated by changing windows.
- [ ] Test reminder with screen off, reboot, cancel after scheduling, revoked notification access. Check no lock-screen content exposure beyond the user's Android lockscreen privacy policy. Test notification access revoke, calendar permission revoke, and offline GitHub failure.
- [ ] Verify fonts, keyboard, accessibility, rotation and voice status. Monitor battery/CPU across 10- and 30-minute sessions; test large non-sensitive fixture datasets. Confirm release lint and dependency vulnerability review. CI workflow is provided but not executed here.
- [ ] Only after these pass, decide whether personal daily use is acceptable. Public release additionally needs a user-owned signing key, threat model review, dependency updates and vulnerability scans, tested backup/recovery, privacy disclosures and distribution-specific review.

## Residual risks and exclusions

This package is a signed, non-debuggable candidate built from source and tested with JVM tests. The workspace cannot connect to your physical phone or boot an Android emulator. Android-specific migration, Keystore behavior, permission transitions, voice, reminders, UI and live provider calls are not verified here. No penetration test, independent audit, measured high-load performance or production certification has been performed. An app with Accessibility and microphone access is inherently sensitive. Grant only features you use; revoke access from Android settings when you no longer need them.

The previous build's database schema is v1; the upgrade is forward-only. Be especially careful if your existing installation contains important records without backups. Preserve any essential information separately before upgrading.
