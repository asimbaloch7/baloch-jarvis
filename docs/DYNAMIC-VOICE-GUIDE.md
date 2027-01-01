# Dynamic voice — v1.3.0

For the current v1.4.0 build and its updated capabilities, see [Context-aware voice guide](CONTEXT-VOICE-GUIDE.md).

## Upgrade and setup
1. Connect your unlocked Galaxy A16 via USB and run `adb devices`; accept the RSA prompt if necessary.
2. Use `adb install -r .\BalochJarvis-v1.3.0-rc.apk`. Do not uninstall or clear app data. The APK uses version code 10, existing application ID and signer; normal in-place update should preserve local data/API key.
3. Open Jarvis → More → Settings → Phone controls, enable **Screen understanding**. Ensure Android Accessibility → Installed apps → Baloch Jarvis voice navigation is enabled. Allow microphone and notifications.
4. Optional: Settings → AI connection → Enable Gemini (saved key required), then enable **Dynamic voice with Gemini**. Unknown eligible spoken requests may be uploaded to Google; explicit names and search terms may be included. Do not speak credentials or sensitive information. No accessibility contents or other app data are included. The Android speech provider may use its own network connection.
5. Agent → Start system-wide voice. Use continuous mode or prefix requests with Hey Jarvis in wake-phrase mode. Stop with the notification's Stop button or say stop listening.

## Real device acceptance checklist

| Speak | Expected |
| --- | --- |
| Open Google and search for coding | Google search intent with the query |
| Get out from Google | Home screen; voice remains active |
| Come back to Jarvis | Jarvis opens |
| Switch over to YouTube | YouTube opens if installed |
| Open WhatsApp and inside WhatsApp search for Asim | WhatsApp opens, accessible search control opens, query entered if exposed |
| Find Asim in WhatsApp | Same search action without requiring an exact command |
| Search here for Asim | Search in the active ordinary app; never guess another target |
| Go home then open YouTube | Preview, confirm, sequential Home then open |
| A paraphrased request not recognized locally | With dynamic Gemini opt-in: bounded structured proposal or an honest refusal; say confirm/cancel |
| Tap on Search | Existing scoped tap confirmation flow |
| Close all tasks / Close all tabs | Existing explicit discard confirmation |
| Screen changes between preview and confirmation | Reject plan |
| Lock phone or tap Stop | Session ends; no further actions |
| Search while a password prompt is visible | Refuse |
| Search while screen understanding is disabled | Require explicit setting |
| WhatsApp with no accessible search editor | No query enters chat composer; explain failure |

If a search field is not exposed, manually open that app's search box and say “search here for Asim”. Some apps require submitting the query manually; the adapter only enters text. Do not expect search results to be opened or messages to be sent automatically. Interface labels and resource IDs can differ by app and language.

## Architecture

```
SpeechRecognizer / visible foreground voice session
    → dispatcher: stop/confirmation → existing exact commands → local natural parser
    → legacy phone actions, routines, planner & personal data
    → optional Gemini structured planning (unknown eligible utterance only)
    → typed VoicePlan + validation, expiry, confirmation, foreground scope
    → sequential action executor
    → Android intents / accessibility globals / bounded search adapter
    → TTS result → resume listening
```

- Local parser is a bounded full-string matcher; aliases share one capability definition.
- Model plan is a strict JSON object with 1–4 typed actions and no arbitrary intent, executable code, shell, tap, or dictation. App names and query strings must occur in the utterance; disallowed actions fail closed. It can propose navigation, launch, search and a single initial scroll. Global navigation is harmless but always confirmed for model proposals.
- UI-specific search uses bounded breadth-first traversal (400 nodes per scan) and up to 20 polls each for app and search UI, with 250 ms delays. Search semantics require a recognized resource ID, hint, or content description; never a generic focused field. Sensitive/truncated/ambiguous UI is rejected; package/window verified immediately before action.
- App launch resolves a package from a unique installed launcher label; no broad package-query permission. Web search uses existing HTTPS intent encoding.
- Cross-app sequential dispatcher, coroutines, bounded cloud response (128 KB), timeout, cancellation checks, no redirects, TLS, encrypted BYOK credential retained. Cloud toggle defaults off and is cleared when Gemini is disabled. No DB schema changes.
- Pending local chains and cloud plans expire in 45 seconds and are bound to the originating window; cloud opt-in is rechecked at confirmation and before every step.
- Physical device integration, Samsung background/voice behavior, real model behavior and app compatibility must still be tested. Not a general remote-control API or production security certification.

Android accessibility action reference: https://developer.android.com/reference/androidx/core/view/accessibility/AccessibilityNodeInfoCompat.AccessibilityActionCompat#ACTION_SET_TEXT
