<p align="center">
  <img src="docs/screenshots/app_icon.jpg" alt="Divulge app icon" width="96" />
</p>

<h1 align="center">Divulge</h1>

<p align="center">
  <strong>Speak raw thoughts. Get polished, intent-aware notes — in the app or floating over any screen.</strong>
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%20(API%2024%E2%80%9337)-3DDC84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Firebase AI Logic" src="https://img.shields.io/badge/Firebase%20AI%20Logic-Gemini-FFCA28?logo=firebase&logoColor=black" />
  <img alt="Cloud Firestore" src="https://img.shields.io/badge/Cloud-Firestore-FFA611?logo=firebase&logoColor=black" />
</p>

<p align="center">
  <img src="docs/screenshots/banner.jpg" alt="Divulge hero banner — raw voice waveform transforming into clean folded notes" width="100%" />
</p>

---

**Divulge** is a mobile-first Android voice dictation and note-formatting app inspired by Wispr Flow. Instead of dumping a messy verbatim transcript, Divulge listens to what you say, removes filler words, respects self-corrections, understands your intent, and produces ready-to-use writing — whether you're drafting an email, capturing tasks, replying in a chat app, or journaling.

Turn on **Float over any app** to place a draggable mic bubble anywhere on screen: tap to speak, tap again to stop, and Divulge automatically pastes the polished text right into the active app's textbox.

---

## Screenshots

> *UI preview mockups matching Divulge's Warm Obsidian & Signal Coral Material 3 design. You can swap these files in `docs/screenshots/` with live device captures anytime.*

| Studio Recording | Float Over Any App | Synced Note Library |
| :---: | :---: | :---: |
| <img src="docs/screenshots/studio.jpg" alt="Divulge Studio screen showing live voice recording waveform and Float over any app toggle" width="240" /> | <img src="docs/screenshots/floating_bubble.jpg" alt="Divulge floating dictation pill confirming auto-paste inside a messaging app input box" width="240" /> | <img src="docs/screenshots/library.jpg" alt="Divulge Library screen showing searchable, filterable note cards" width="240" /> |
| Record with live waveform feedback, choose an output mode (`Auto`, `Note`, `Tasks`, `Email`, `Chat`, `Brief`, `Journal`), or toggle the system-wide floater. | Tap the edge-snapping floating bubble in any app, speak naturally, and stop to auto-paste formatted text straight into the focused input field. | Browse, search, filter, and pin your formatted notes, action items, and original transcripts — synced privately with Cloud Firestore. |

---

## Features

- **Instant Voice Transcription & Intent Detection** — Powered by Firebase AI Logic (`gemini-4-hydrogen` with automatic transient-failure failover to `gemini-3.5-flash-lite`) returning structured JSON for title, verbatim transcript, polished output, detected intent, action items, and tags.
- **7 Output Modes** — `Auto Detect`, `Clean Note`, `Action Items`, `Email Draft`, `Quick Message`, `Summary`, and `Journal Entry`.
- **5 Writing Tones** — `Natural`, `Concise`, `Professional`, `Warm`, and `Direct`, plus optional per-note instructions.
- **Smart Cleanup** — Strips filler words (*um*, *uh*, *you know*, false starts) and naturally applies mid-sentence self-corrections (e.g., *"meet Tuesday — actually Wednesday at 3"* → *"Wednesday at 3"*).
- **Float Over Any App & Auto-Paste** — A foreground microphone service (`FloatingDictationService`) displays a draggable, edge-snapping bubble above any app. Paired with the opt-in `DivulgeAccessibilityService`, formatted text is inserted directly into the active textbox (with automatic clipboard fallback if the field can't be edited directly).
- **Type or Paste Rough Text** — Clean up typed drafts or pasted meeting notes using the same intent-aware formatting pipeline.
- **Personal Vocabulary & Standing Instructions** — Add custom spellings (names, acronyms, jargon) and default instructions synced to your profile preferences.
- **Searchable, Pinnable Cloud Library** — Filter by category or pinned status, search across notes, intents, and tags, inspect raw transcripts vs. formatted output, copy/share in one tap, or delete notes.
- **Adaptive Phone & Tablet Layout** — Uses Material 3 `NavigationBar` on compact screens and switches smoothly to a `NavigationRail` / wider layout on medium and expanded screens with full edge-to-edge support.
- **Google Sign-In & Private Sync** — Uses Jetpack Credential Manager for Google Sign-In and enforces per-user isolation in Firestore security rules.

---

## How Floating Dictation Works

1. Toggle **Float over any app** in **Studio** or **Settings**.
2. Grant the guided permissions:
   - **Microphone** (`RECORD_AUDIO`) to capture voice only while recording.
   - **Display over other apps** (`SYSTEM_ALERT_WINDOW`) to show the draggable bubble.
   - **Notifications** (`POST_NOTIFICATIONS`, Android 13+) for foreground recording controls.
   - **Divulge Auto-Paste** (Accessibility Service, optional) to paste directly into the focused textbox.
3. Switch to any messaging, email, or notes app and tap the floating mic.
4. Speak naturally, then tap the bubble again to stop — Divulge transcribes, formats, and pastes your polished text automatically (or copies it to your clipboard as a fallback).

---

## Permissions & Privacy

| Permission / Service | Why It's Used |
| :--- | :--- |
| `INTERNET` | Sends encrypted audio/text to Firebase AI Logic and syncs notes to Cloud Firestore. |
| `RECORD_AUDIO` | Records audio strictly while you actively tap record (in-app or via the floating bubble). |
| `SYSTEM_ALERT_WINDOW` | Renders the opt-in draggable floating dictation bubble above other apps. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` | Keeps recording reliable while you're in another app, with a visible notification and quick turn-off action. |
| `POST_NOTIFICATIONS` | Displays the active bubble status notification on Android 13+. |
| `BIND_ACCESSIBILITY_SERVICE` *(opt-in)* | Inserts Divulge's formatted dictation into your currently focused textbox. **Never reads or transmits screen content.** |

All user notes and preferences are stored under the authenticated user's UID and protected by zero-trust Firestore security rules (`firestore.rules`).

---

## Tech Stack

- **Language:** Kotlin `2.4.21`
- **UI:** Jetpack Compose (BOM `2026.06.01`), Material 3, edge-to-edge window insets, Coil `2.7.0`
- **Architecture:** MVVM with `ViewModel`, Kotlin Coroutines & `StateFlow` / `collectAsStateWithLifecycle`
- **AI:** Firebase AI Logic (`firebase-ai`, BOM `35.1.0`) with App Check (`recaptcha` + `debug` provider) and structured JSON schemas
- **Auth:** Firebase Authentication + Google Sign-In via Jetpack Credential Manager (`androidx.credentials`, `googleid`)
- **Backend / Sync:** Cloud Firestore with real-time snapshot listeners and security rules tested locally via Firebase Emulator
- **Audio Capture:** Android `MediaRecorder` (`audio/mp4`, mono AAC, inline upload capped at 18 MB)
- **Build System:** Gradle Kotlin DSL (`.gradle.kts`), AGP `9.1.1`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/
│       │   ├── AppCheckInit.kt
│       │   ├── MainActivity.kt
│       │   ├── auth/
│       │   │   └── AuthHelper.kt
│       │   ├── data/
│       │   │   ├── DivulgeAiService.kt
│       │   │   ├── DivulgeRepository.kt
│       │   │   ├── FirestoreErrorHandler.kt
│       │   │   ├── Models.kt
│       │   │   └── VoiceRecorderManager.kt
│       │   ├── overlay/
│       │   │   ├── DivulgeAccessibilityService.kt
│       │   │   ├── FloatingDictationService.kt
│       │   │   └── OverlayPermissions.kt
│       │   └── ui/
│       │       ├── DivulgeViewModel.kt
│       │       ├── components/
│       │       │   ├── FloatingBubbleCard.kt
│       │       │   └── StudioComponents.kt
│       │       ├── screens/
│       │       │   ├── AuthScreen.kt
│       │       │   ├── LibraryScreen.kt
│       │       │   ├── NoteDetailScreen.kt
│       │       │   ├── PreferencesScreen.kt
│       │       │   └── StudioScreen.kt
│       │       └── theme/
│       │           ├── Color.kt
│       │           ├── Theme.kt
│       │           └── Type.kt
│       └── res/xml/
│           └── divulge_accessibility_service.xml
├── docs/screenshots/
│   ├── app_icon.jpg
│   ├── banner.jpg
│   ├── floating_bubble.jpg
│   ├── library.jpg
│   └── studio.jpg
├── firebase-blueprint.json
├── firebase.json
├── firestore.rules
└── firestore.test.js
```

---

## Getting Started

### Prerequisites

- Android Studio (latest stable supporting AGP `9.1.1` / JDK 11+)
- An Android device or emulator running **API 24+**
- A Firebase project with **Authentication (Google Sign-In)**, **Cloud Firestore**, **Firebase AI Logic**, and **App Check** enabled

### Local Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/<your-username>/divulge.git
   cd divulge
   ```

2. **Connect Firebase**
   - Place your Firebase project's `google-services.json` inside `app/`.
   - Register your debug/release SHA-1 and SHA-256 fingerprints in the Firebase Console so Google Sign-In via Credential Manager works.
   - Update `app/src/main/res/values/firebase_applet_config.xml` with your Firestore database ID and App Check reCAPTCHA site key (if using a custom named database).
   - *Note:* Divulge uses **Firebase AI Logic** authenticated by **Firebase App Check**, so no `GEMINI_API_KEY` is required or embedded in the APK.

3. **Build & Run**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Or open the project in Android Studio and press **Run**.

4. **Test Firestore Security Rules (optional)**
   ```bash
   firebase emulators:exec --only firestore "node --test firestore.test.js"
   ```

> **Note:** On debug builds, App Check initializes the debug provider. Check Logcat for the debug token if needed and register it in Firebase Console → App Check.

---

## Contributing

Contributions, bug reports, and feature ideas are welcome! Feel free to open an issue or submit a pull request.

## License

Add your preferred license (e.g., MIT or Apache 2.0) in a `LICENSE` file before publishing.
