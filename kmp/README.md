# Quick Pitch, Kotlin Multiplatform

Practice pitching out loud and get feedback on every take. One codebase for Android, iPhone, desktop (Windows, macOS, Linux) and the web.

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
| Android | `./gradlew :androidApp:installDirectRelease` |
| iPhone | On a Mac, open `iosApp/iosApp.xcodeproj` in Xcode, choose your team under Signing & Capabilities, and press Run |
| Desktop | `./gradlew :app:run` |
| Desktop installer | `./gradlew :app:packageDistributionForCurrentOS` |
| Web, while developing | `./gradlew :app:wasmJsBrowserDevelopmentRun` |
| Web, to deploy | `./gradlew :app:wasmJsBrowserDistribution`, then host `app/build/dist/wasmJs/productionExecutable` |
| Tests | `./gradlew :core:jvmTest :app:jvmTest` |
| iPhone tests, on a Mac | `./gradlew :core:iosSimulatorArm64Test :app:iosSimulatorArm64Test` |

On Windows, use `gradlew.bat`.

Judge smoothness on the release build. Android debug builds of any Compose app are much slower.

### Install it on an iPhone

Apple only runs apps that are signed for a person's own phone, or that come from the App Store. So `quick-pitch.ipa` in each release is unsigned, and you sign it with your own Apple ID as you install it. It needs iOS 15 or newer and a Windows or Mac computer.

1. On the computer, download `quick-pitch.ipa` from [releases/latest](https://github.com/JasperRosales/quick-pitch.io/releases/latest).
2. Install [Sideloadly](https://sideloadly.io) or [AltStore](https://altstore.io). They are made by other people, not by Apple or this project, and they sign in with your Apple ID, so you may prefer to use a spare one.
3. Connect the iPhone with a cable, open the `.ipa` in that program and sign in.
4. On the iPhone, open Settings, then General, then VPN & Device Management, and trust your Apple ID. On iOS 16 or newer, also turn on Developer Mode in Settings, under Privacy & Security.

With a free Apple ID, [Apple makes the app stop opening after 7 days](https://developer.apple.com/support/compare-memberships/). Install it again to carry on. The Apple Developer Program, $99 a year, removes that limit and is the only way onto TestFlight and the App Store.

## Releases

Every push to `main` that changes the app runs the tests, builds the Android and iPhone apps and publishes both as a new release. The latest one is always at [releases/latest](https://github.com/JasperRosales/quick-pitch.io/releases/latest). The workflow is `.github/workflows/android-release.yml`, and you can also start it by hand from the Actions tab, where it is called **Release**. The iPhone part is in `iphone.yml` next to it. That one also runs on other branches, without publishing, and keeps pictures of the app running.

### How updates reach people

- **Android, from GitHub:** when a newer release is out, a bar on the home screen offers it. One tap downloads the APK, checks it against GitHub's checksum and opens the phone's installer. The first time, Android asks the person to allow installs from Quick Pitch. This only works between releases with the same signing key, so set one up first. Until then the bar opens the website instead.
- **Android, from Google Play:** Google updates it. Apps there aren't allowed to update themselves, so that build leaves all of this out. The two builds are the `direct` and `play` flavors in `androidApp`.
- **iPhone:** Apple doesn't let an app install anything, so the bar opens the website with the steps.

### Set up the Android signing key once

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

To build one yourself, set `ANDROID_KEYSTORE_FILE` and `ANDROID_KEYSTORE_PASSWORD`, then run `./gradlew :androidApp:bundlePlayRelease -PbuildNumber=<a number higher than the last upload>`.

The app and its Google Play listing both link to [PRIVACY.md](../PRIVACY.md). Update it whenever the app starts to store or send something new.

### Keep the key safe

Back up `release.jks` and its password somewhere private. Never commit them. If you lose them, nobody can update their installed app.

## Layout

| Folder | Contents |
| --- | --- |
| `core` | Modes, scoring, file importers, storage and speech tracking. No UI. |
| `app` | Every screen, plus a thin layer per platform for the microphone, files and playback. |
| `androidApp` | The Android entry point and packaging. |
| `iosApp` | The Xcode project: the iPhone entry point, the speech engine wrapper and a test that runs the whole app. |

The speech engine is [Vosk](https://alphacephei.com/vosk/). Its iPhone build comes from the [react-native-vosk](https://github.com/riderodd/react-native-vosk) package, which `iosApp/speech.sh` downloads and checks against a known hash.

The speech model is `../public/model.tar.gz`, the file the original web app uses. The build bundles it from there, so keep it if you remove the Next.js app.

To add a mode, add an entry to `core/src/commonMain/kotlin/io/quickpitch/core/Modes.kt`. Everything else picks it up. To give it its own look, add a colour to `skins`, an outfit in `outfitOf`, and a scene and small icon in `Scenes.kt`.

## Limits

- The speech model understands English only.
- Structure is judged by listening for typical phrases, so an unusual wording can be missed.
- The recogniser drops some "um"s, so treat the filler count as a minimum.
- Slides show their text and notes, not their pictures.
- Google Play takes an app bundle, not an APK. Build one with `./gradlew :androidApp:bundlePlayRelease`.
