# Context-aware voice navigation — v1.4.0

## Device setup

Install the signed APK using `adb install -r .\BalochJarvis-v1.4.0-rc.apk`. Keep existing app data; same application ID/signing certificate, version code 11. After the update, open Settings → Accessibility → Installed apps → Baloch Jarvis voice navigation. If Android disconnects the service, re-enable it manually. Enable **Screen understanding** under Jarvis → More → Settings → Phone controls. Allow microphone and notifications, then use Agent → Start system-wide voice. In wake-phrase mode say "Hey Jarvis" before each request, or use continuous (not wake-phrase) mode.

## Physical-device acceptance checklist (not yet executed)

| Request | Expected behavior |
| --- | --- |
| Open Facebook | Native installed Facebook, or Lite if the standard app is unavailable |
| Scroll down | A semantic scroll action or one scoped swipe on an ordinary screen |
| Scroll up again | Reverse direction in the foreground app |
| Open Facebook and scroll down | Wait for Facebook package, then scroll directly |
| Scroll down twice | Two bounded scrolls in the same verified app |
| Open Whats App | WhatsApp recognized despite transcription splitting the name |
| Tap search | Find actual search toolbar/pill and activate the clickable target |
| Search here for Asim | Enter query in verified search editor only |
| Open WhatsApp and search for Asim | Launch, identify search control, wait for a verified editor, enter query |
| Tap the search icon in WhatsApp | Open search field without entering text |
| Open Facebook and tap Notifications | Preview the explicit label action, confirm, then open verified app and select unique exposed control |
| Read screen | Speak accessible control labels, or explain when not available |
| Screen changes mid-chain | Stop context-dependent action; don't operate in the wrong app |
| Password/permission/payment screen | Refuse generic manipulation |
| Search control isn't exposed or query might go to composer | Fail with specific explanation; never guess coordinates or send a chat |
| Stop listening or lock phone | Stop session |

The installed app versions, localization, custom UI, and Android accessibility protections can prevent a search or scroll. A keyboard window may temporarily be active; v1.4.0 enables the Android interactive-window flag to resolve only a unique active/focused application when the keyboard itself owns the active window, without collecting other applications' content.

## Internals

- **AppTargetPolicy:** normalize known speech variants without treating the word "App" in "Whats App" as a generic suffix, match unique launcher-visible app labels, prefer known native package for standard/light variants. No broad package-query permission.
- **NaturalVoice and VoicePlanPolicy:** bounded local structured actions (maximum 4) and typed Gemini plans. Local explicit app opens, search openings, searches and scrolls can chain directly. Model proposals and generic label selections require confirmation; no arbitrary shell, code, intents, destructive or financial operations.
- **DynamicVoiceExecutor:** verify package after launch before proceeding with a context-dependent action, and verify active package at each step. Global navigation clears scope. Stop on failure or cancellation.
- **Accessibility adapter:** use real resource IDs, content descriptions, recognized search hints and nearby semantic ancestor containers; activate the nearest unique clickable parent rather than assuming the label is itself clickable. Focus and fill only a verified search editor (Android ACTION_SET_TEXT), never a chat composer or arbitrary edit field. Distinct conflicting search controls are not chosen by guess.
- **Scroll adapter:** prioritize the largest visible ordinary semantic scroll container, native directional scroll actions, then forward/backward for vertical scrolling. Use one bounded gesture only for a fully inspected ordinary screen with unchanged scope. Search/scroll inspection visits a bounded 900 nodes per scan and excludes marked sensitive subtrees; password, sensitive editor/root and known protected packages are blocked. No screenshots/background UI monitoring, no data-sensitive bypass, no text or screen uploads.
- **Trust boundary:** Accessibility can operate only on UI exposed by Android and third-party apps. Android security restrictions remain in force. Jarvis does not attempt to unlock, interact with protected credentials, submit payment or send a message as a search side-effect. Android speech provider may use its own network.
- If a request fails, note the exact spoken response and app screen. In WhatsApp, do not share private chat names/messages: send a redacted screenshot of the top search area and error text only. This helps diagnose the genuine device-specific UI, which is not available in the build environment.

Reference: Android Accessibility actions and interactive-window flag: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction and https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_RETRIEVE_INTERACTIVE_WINDOWS.
