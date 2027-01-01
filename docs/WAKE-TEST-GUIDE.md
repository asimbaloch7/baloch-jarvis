# 1.5.0 Wake Test edition — phone acceptance

This edition is a **separate application**, package `com.balochcoder.assistant.jarvis.waketest`, label **Jarvis Wake Test**. It does not replace the originally installed Baloch Jarvis package. It uses its own storage and test certificate. The original signing key is not available after workspace cleanup. Do not uninstall or clear the original app to install the test. The test edition does not import its saved API key, memory, projects, notifications, or conversation history. A Gemini API key is **not needed** for local wake and app-launch tests.

## Changes
- English recognition in wake mode (en-US); narrowly match common speech-recognition spellings and punctuation. Alternate recognition candidates may acknowledge the standalone wake phrase but cannot execute an alternate command.
- After “Hey Jarvis,” the follow-up window is refreshed once when the new recognition turn becomes ready. It cannot keep renewing across idle retries. Saying the wake phrase and actual command together remains supported.
- Short acknowledgement TTS has a short, bounded completion watchdog; unavailable playback must not block listening forever. Recognition errors and retry conditions surface in the visible session status, including the last failure after the session ends.
- Prefer the offline recognizer. If its language model or service is unavailable, fall back once to the configured Android recognizer, which may use the network. Recognition retries are bounded, with increasing delays, and the original ten-minute wake session limit remains. No new microphone or background privileges.
- Supplied test edition uses its own package-specific notification/provider identity. Original app data is isolated by Android. Generic accessibility-based screen operations also refuse both Jarvis edition packages.

## Install and test
1. Stop voice in the original app. Keep the original installed. If needed, turn off its voice accessibility service temporarily to prevent competing sessions.
2. Install the separate APK from Downloads with PowerShell:

       adb install -r "$env:USERPROFILE\Downloads\BalochJarvis-v1.5.0-waketest.apk"

3. Open Jarvis Wake Test. Settings → Accessibility → Installed apps → Jarvis Wake Test voice navigation → enable it manually. Allow microphone and notification permissions. The existing app's permissions do not transfer.
4. Agent → voice button → Start Hey Jarvis mode. Wait for “Say Hey Jarvis” status; use English speech and sufficient media volume.
5. Say “Hey Jarvis” and wait for “Yes, I'm listening” or visible “Speak now” status. Say “open camera.” Also test “Hey Jarvis, open Facebook” as one phrase, then “Hey Jarvis, go home.” Test silence, stop listening, screen-off, and permission revocation.
6. If a speech recognition alert repeats with no action, open the test app and report the exact status on the voice card (including the last error when stopped). Check Android speech/TTS languages and microphone permissions. No API key, raw log with notification text, or private screenshot is needed.

Native recognizer sounds are controlled by Android's speech provider and may still occur. This is turn-based recognition inside an explicitly started microphone session, not continuous dedicated hotword detection or speaker authentication. Device test is required to confirm the fix on the Galaxy A16; not an always-on assistant.

## Reproduce
With Android Studio/SDK and JDK, build `./gradlew -PjarvisTestEdition=true testDebugUnitTest assembleDebug`. The standard app ID stays unchanged when omitting the property. An independently built APK signed with another key cannot update a previously signed APK even if the package ID matches. Use a user-managed signing key for future durable releases. Never publish a private keystore.

## Build verification — 1.5.0-waketest
- 132 JVM tests passed against the full compiled application JAR, including 10 wake-gate tests. Android SDK 35 / Kotlin 1.9.24 / Compose compiler 1.5.14 direct build, AAPT2/D8/zipalign/apksigner. Normal Gradle build attempted; Android Gradle Plugin 8.7.3 could not be resolved in this environment, so no full Gradle or Android lint run.
- Version code 12, package `com.balochcoder.assistant.jarvis.waketest`, separate label and certificate. Non-debuggable; cleartext and backup disabled; AndroidX initialization provider and signature receiver permission scoped to this package.
- APK SHA256 `39ca96e1944c8eab8be824fdbebce5946000248644bf18b18b3572b8f6cc51dc`; separate test signer SHA256 `841f72bd7c373c947bb59a5dece2cb57a3cd068239326a18e2349ff156429e07`. APK v3 signature, ZIP integrity, 16 KiB alignment and manifest verified. 13,371 DEX classes; all prior non-app dependency classes retained, plus Kotlin/Coroutine service metadata and native ABIs.
- No live speech/TTS/Accessibility/physical device test. A successful package build and JVM tests do not guarantee Android voice service behavior on your phone. Keep original app and report the observed test status.
