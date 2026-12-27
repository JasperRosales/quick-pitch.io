# Quick Pitch, Kotlin Multiplatform

Practice pitching out loud and get feedback on every take. One codebase for Android, desktop (Windows, macOS, Linux) and the web.

## What it does

- **Quick pitch.** Deals a random topic, gives you a moment to think, then puts you on stage.
- **Seven modes.** Business, Debate, Elevator, Sales, Academic, Interview and Story. Each has its own topics, time limits, structure, scoring weights and follow-up questions.
- **Your own material.** Import PowerPoint, Word, PDF, text or Markdown, or write a script in the app. Scripts become a teleprompter that follows your voice. Slides show your speaker notes and record how long you spent on each.
- **On stage.** Countdown timer split into the parts of the pitch, pause and resume, live pace and filler count.
- **Feedback every time.** Pace, clarity, structure, persuasion, delivery and timing, plus one thing to fix and a drill for it. Play the recording back from any word.
- **History.** Every pitch, score and recording, with your trend over time.

Speech recognition, scoring and storage all happen on the device. Gemini feedback is optional, and only the transcript is sent, only when you ask. With a free key, Google may use what you send to improve its products.

### Connecting Gemini

Tap **Get my free key** in Settings or under your feedback. Google's key page opens. Copy your key there and come back, and the app picks it up from the clipboard, checks it with Google and saves it. Google has no way for an app to fetch a key without that copy step. The clipboard is read only after you tap, and nothing on it is used unless it looks like a Gemini key.

Google asks for an account aged 18 or over, and some schools block AI Studio. A personal account works then.

## Spout

The mascot is a jug, because it is a pitcher. Its juice always means something: thinking time left before a quick pitch, speaking time left on stage, and your score afterwards. It dresses for each mode, moves with your voice, dozes when you pause and worries in the last ten seconds.

Spout is drawn in code, in `app/src/commonMain/kotlin/io/quickpitch/app/ui/Spout.kt`, so there are no image files to export. `Scenes.kt` next to it holds the poster for each mode, and `Theme.kt` holds the colours.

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

## Releases

Every push to `main` that changes the app runs the tests, builds the APK and publishes it as a new release. The latest one is always at [releases/latest](https://github.com/JasperRosales/quick-pitch.io/releases/latest). The workflow is `.github/workflows/android-release.yml`, and you can also start it by hand from the Actions tab.

### Set up the signing key once

Android only installs an update that has the same key as the version already on the phone. Until you add a key, each release gets a temporary one, so people have to uninstall before they can move to the next version.

1. Create the key, and choose a password when it asks. Run this outside the repo folder.

   ```
   keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias quickpitch -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Quick Pitch"
   ```

2. Turn the file into text.
   - Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$pwd\release.jks")) | Set-Clipboard`
   - macOS: `base64 -i release.jks | pbcopy`
   - Linux: `base64 -w0 release.jks`
3. On GitHub, open Settings, then Secrets and variables, then Actions. Add two repository secrets: `ANDROID_KEYSTORE` with that text, and `ANDROID_KEYSTORE_PASSWORD` with the password.

### Google Play

Google Play takes an app bundle (`.aab`), not an APK. Once the signing key is set up, every run of the workflow also keeps one: open the run in the Actions tab and download `quick-pitch-google-play` under Artifacts. Each run has a higher version number than the last, which Google Play requires.

To build one yourself, set `ANDROID_KEYSTORE_FILE` and `ANDROID_KEYSTORE_PASSWORD`, then run `./gradlew :androidApp:bundleRelease -PbuildNumber=<a number higher than the last upload>`.

The app and its Google Play listing both link to [PRIVACY.md](../PRIVACY.md). Update it whenever the app starts to store or send something new.

### Keep the key safe

Back up `release.jks` and its password somewhere private. Never commit them. If you lose them, nobody can update their installed app.

## Layout

| Folder | Contents |
| --- | --- |
| `core` | Modes, scoring, file importers, storage and speech tracking. No UI. |
| `app` | Every screen, plus a thin layer per platform for the microphone, files and playback. |
| `androidApp` | The Android entry point and packaging. |

The speech model is `../public/model.tar.gz`, the file the original web app uses. The build bundles it from there, so keep it if you remove the Next.js app.

To add a mode, add an entry to `core/src/commonMain/kotlin/io/quickpitch/core/Modes.kt`. Everything else picks it up. To give it its own look, add a colour to `skins`, an outfit in `outfitOf`, and a scene and small icon in `Scenes.kt`.

## Limits

- The speech model understands English only.
- Structure is judged by listening for typical phrases, so an unusual wording can be missed.
- The recogniser drops some "um"s, so treat the filler count as a minimum.
- Slides show their text and notes, not their pictures.
- Google Play takes an app bundle, not an APK. Build one with `./gradlew :androidApp:bundleRelease`.
