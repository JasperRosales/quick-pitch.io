# Quick Pitch, Kotlin Multiplatform

Practise pitching out loud and get feedback on every take. One codebase for Android, desktop (Windows, macOS, Linux) and the web.

## What it does

- **Quick pitch.** Deals a random topic, gives you a moment to think, then puts you on stage.
- **Seven modes.** Business, Debate, Elevator, Sales, Academic, Interview and Story. Each has its own topics, time limits, structure, scoring weights and follow-up questions.
- **Your own material.** Import PowerPoint, Word, PDF, text or Markdown, or write a script in the app. Scripts become a teleprompter that follows your voice. Slides show your speaker notes and record how long you spent on each.
- **On stage.** Countdown timer split into the parts of the pitch, pause and resume, live pace and filler count.
- **Feedback every time.** Pace, clarity, structure, persuasion, delivery and timing, plus one thing to fix and a drill for it. Play the recording back from any word.
- **History.** Every pitch, score and recording, with your trend over time.

Speech recognition, scoring and storage all happen on the device. Gemini feedback is optional: paste your own key in Settings, and only the transcript is sent, only when you ask.

## Run it

Needs JDK 17 or newer. Android also needs the Android SDK.

| Target | Command |
| --- | --- |
| Android | `./gradlew :androidApp:installRelease` |
| Desktop | `./gradlew :app:run` |
| Desktop installer | `./gradlew :app:packageDistributionForCurrentOS` |
| Web, while developing | `./gradlew :app:wasmJsBrowserDevelopmentRun` |
| Web, to deploy | `./gradlew :app:wasmJsBrowserDistribution`, then host `app/build/dist/wasmJs/productionExecutable` |
| Tests | `./gradlew :core:jvmTest :app:jvmTest` |

On Windows, use `gradlew.bat`.

Judge smoothness on the release build. Android debug builds of any Compose app are much slower.

## Layout

| Folder | Contents |
| --- | --- |
| `core` | Modes, scoring, file importers, storage and speech tracking. No UI. |
| `app` | Every screen, plus a thin layer per platform for the microphone, files and playback. |
| `androidApp` | The Android entry point and packaging. |

The speech model is `../public/model.tar.gz`, the file the original web app uses. The build bundles it from there, so keep it if you remove the Next.js app.

To add a mode, add an entry to `core/src/commonMain/kotlin/io/quickpitch/core/Modes.kt`. Everything else picks it up.

## Limits

- The speech model understands English only.
- Structure is judged by listening for typical phrases, so an unusual wording can be missed.
- The recogniser drops some "um"s, so treat the filler count as a minimum.
- Slides show their text and notes, not their pictures.
- Before publishing to Google Play, replace the debug signing key in `androidApp/build.gradle.kts`.
