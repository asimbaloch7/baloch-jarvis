# Historical reference: Voice assistant 0.2.0

> This file documents the earlier edition only. For current 0.3.0 installation and cross-app controls, use JARVIS-SYSTEM-DESIGN.md instead.

## Install the update

Use `adb install -r BalochAssistant-v0.2.0-debug.apk`. The update uses the same application ID, original debug signing certificate, and database schema as 0.1.0 with an incremented versionCode. A successful in-place update preserves SQLite data. Do not uninstall if your saved tasks, notes, or projects matter. API keys and chat conversations are session-only and must be re-entered after process death/update. A locally built APK with a different signing certificate cannot replace the distributed build.

## Chat layout

The composer is measured independently of the shrinking chat history. The top and bottom navigation bars hide while the Android IME is visible. The scaffold's padding and IME insets are consumed once. The input caps itself at three lines and the 48/50 dp send and voice buttons sit beside it. Keyboard Send and the send icon submit to the hybrid router; explicit local commands execute without Gemini, and cloud text requests are reviewed before transmission.

## Voice interaction

Tap the distinct blue waveform circle. Choose Gemini voice (if you have an API key) or local voice. On first use, grant microphone permission. Speak a command. The app submits the final recognized utterance automatically. A direct command like `open camera` launches the Android camera immediately. In conversation, the app reads replies using Android TextToSpeech and starts a fresh, bounded recognition turn after synthesis finishes. For a pending saved-data or cloud-proposed action, say `approve` or `cancel`. Say `stop listening`, `end conversation`, `end call`, or tap the blue stop button. Voice replies stop when the app backgrounds; launch the voice shortcut or reopen the app to resume. The app does not continuously listen while backgrounded and is not a full-duplex Gemini Live audio streaming client. It does not record/store raw audio. The configured Android speech service may use a network provider. If the native RecognitionService is unavailable, the system voice activity is a single-command fallback that also auto-submits; it does not provide the continuous conversation loop. Gemini voice consent applies to one session, and up to six recent cloud turns are submitted to maintain conversational context; local database entries and notifications are not added automatically.

## Commands

| Say | Action |
|---|---|
| Open camera | Opens Android camera |
| Open Google and search for programming | Opens web results |
| Search YouTube for Kotlin tutorials | Opens YouTube search results |
| Open WhatsApp / Chrome / any installed exact app name | Launches visible launcher activity if available |
| Navigate to Peshawar | Opens map search, not autonomous navigation |
| Volume up / down / set volume to 50 percent | Changes media volume |
| Turn on flashlight / turn flashlight off | Controls torch, if hardware available and permission granted |
| Dial a phone number | Opens dialer; owner taps Call |
| Turn on Wi-Fi / Bluetooth | Opens relevant protected settings page; owner toggles it |
| Show today / show projects / read notifications / recall a note | Reads local summaries and notes |
| Create a task Review DSA / remember a thought / remind me to study tomorrow at 20:00 | Proposes a local saved item; say approve to save |
| Draft reel AI models / follow up Waha Green | Proposes a draft; approve to save, share manually |

For flashlight permission use More → Settings → Allow flashlight control. Notification summaries require Notification Listener permission; reminder alerts require POST_NOTIFICATIONS. No automatic calls or messages, arbitrary shell, lock bypass, app screen tapping, or hidden access. These are OS-sanctioned APIs, not ADB running permanently in your phone. Other apps and hardware may not expose all actions.

## Home screen button

Open More → Settings → Add voice button to home screen, accept the launcher prompt, and drag the new circular shortcut wherever convenient, including the dock if One UI supports it. Tap the shortcut, then confirm the voice session. It is a pinned launcher shortcut, not a global screen overlay, not a copy of another product's launcher, and not a system assistant replacement.

## Device tests

- Update 0.1.0 via `adb install -r`; confirm existing tasks and memories remain.
- Open Agent, type a long message, confirm the keyboard and both icons stay visible; send with the arrow or keyboard action.
- Set the model to `gemini-3.5-flash-lite` and enter a valid key. Test a cloud question; verify readable errors for unavailable models.
- Start voice and grant permission. Say “Open camera”; camera should open without manual Send. Return to Assistant and start voice again. Say “Open Google and search for programming”; verify search query.
- Ask two follow-up Gemini questions aloud; verify the reply speech and re-listening. Say stop listening. Check microphone is not active once stopped or app is backgrounded.
- Ask to create a task, approve by voice and verify data. Cancel a second task and verify it did not save.
- Test volume, torch after permission, dialer without placing a call, protected settings launch, notification summary. Deny microphone permission and test usable status message.
- Pin home shortcut, open it and confirm the conversation. Confirm that a denied pin prompt does not create an icon.

Runtime behavior depends on Samsung OS, installed speech/STT/TTS service(s), launcher, permissions, and available Gemini project/model. Actual physical phone tests must be completed by the owner.
