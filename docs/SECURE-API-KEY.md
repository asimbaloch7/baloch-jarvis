# Secure Gemini credential storage — Baloch Jarvis

> Introduced in 0.3.1. Version 0.3.2 retains the same encrypted storage and signing certificate. Typed chat uses one-tap Send, with no additional cloud confirmation dialog.

## User flow

1. Update the existing Jarvis application with `adb install -r`. The package ID and signing certificate match 0.3.0; versionCode is 4. Do not uninstall first.
2. Open More → Settings → Hybrid AI.
3. Tap **Add API key**, paste a personal Gemini API key, and select **Save securely**.
4. The dialog closes and only the saved status remains. The credential is never pre-filled or revealed.
5. To change the credential use **Replace API key**. To disable Gemini, select **Remove API key** and confirm. Local projects, tasks and notes are unaffected.
6. Version 0.3.0 held the key only in process memory and has no stored credential to migrate. Enter it once in this update.

## Architecture and protection

- `CredentialCipher`: versioned AES-256-GCM ciphertext format with a fresh provider-generated nonce and an authenticated tag. Additional authenticated data binds the record to the app and Gemini credential purpose.
- `GeminiCredentialStore`: app-private SharedPreferences contain a single ciphertext record (version, IV and ciphertext/tag). Android Keystore generates and holds the non-exportable AES key. No unencrypted persistence fallback. App backup is disabled in the manifest.
- `AgentViewModel`: observes only loading/missing/saved/unavailable state, handles serial save/remove operations on IO, and validates the persisted record on startup and reads the key transiently per authorized Gemini request. No key in Compose state outside entry dialog, saved instance state, task database, chat history, or logs.
- The dialog uses password transformation, password keyboard with autocorrection disabled and secure-window policy to prevent ordinary screenshots. It is never pre-filled. Closing the dialog discards the draft; saving does not display plaintext.
- The cloud request sends the API key in an HTTPS request header to the existing Gemini endpoint; not in the URL or body. The key must be available transiently in process memory for authentication. Avoid sharing keys, use provider restrictions and revoke a compromised key at Google. This is a personal debug APK; it is not guaranteed secure on a rooted, compromised or actively debugged device.
- Removing discards the encrypted record and attempts to delete its Keystore encryption key. This only removes the credential from Jarvis, not the API key in the Google project.
- Loss of the record or Keystore (including app data clearing, uninstall, or exceptional Keystore errors) requires entry again. Device migration/backup is intentionally unsupported.
- Key format validation is local. Saving does not test quota, model access, or validity with Google; the next consented cloud request does.

## Verification

34 JVM tests pass: all 27 existing tests and seven new crypto tests (round trip, nonce uniqueness, tamper detection, AAD binding, wrong key, version/corruption handling, input validation). These exercise JCA AES-GCM, not Android-specific Keystore persistence.

After installation, manually verify on actual device:
- Save your key once; close this dialog and return to Settings. Confirm no key characters or plaintext field remain.
- Ask a harmless Gemini question via the Send icon; verify success. Force-stop Jarvis via Settings or `adb shell am force-stop com.balochcoder.assistant.jarvis`, relaunch, and check saved status and another cloud question.
- Restart the phone and unlock it; launch Jarvis and check saved status, then verify cloud request.
- Confirm the secure input dialog does not permit a normal screenshot. Cancel a replacement and verify original credential still works.
- Replace with a valid alternative key only if available; confirm persistence after restart.
- Remove and confirm offline status after process restart. Verify local data is intact.
- Re-add if desired. No API key needs to be shared with the developer or entered in ADB.
- Do not use app data clearing or uninstall for restart testing; they remove all local data.

The supplied debug APK was built and statically verified; physical-device/Keystore instrumentation tests were not available in the build environment.
