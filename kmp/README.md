# Quick Pitch, Kotlin Multiplatform

Practice pitching out loud and get feedback on every take. One codebase for Android, iPhone, desktop (Windows, macOS, Linux) and the web.

## What it does

- **Quick pitch.** Deals a random topic, gives you a moment to think, then puts you on stage.
- **Topics that keep growing.** The app downloads its topic list from [`topics.md`](../topics.md), so new ones reach people without an update. Offline, it uses the last list it got.
- **Topics to order.** With Gemini connected, it writes ten new topics for the mode you're in, about any subject you name.
- **Seven modes.** Business, Debate, Elevator, Sales, Academic, Interview and Story. Each has its own topics, time limits, structure, scoring weights and follow-up questions.
- **Live Q&A.** A spoken conversation with an investor, debate opponent, executive, customer, panelist, interviewer or listener. They ask out loud, notice when you have finished answering, and reply by themselves. It all works without a connection: the device listens, asks about what was missing from your answer, and speaks with an offline voice. If you have connected Gemini, you can choose it for closer follow-ups. Feedback covers all your answers.
- **Your own material.** Import PowerPoint, Word, PDF, text or Markdown, or write a script in the app. Scripts become a teleprompter that follows your voice. Slides show your speaker notes and record how long you spent on each.
- **On stage.** Countdown timer split into the parts of the pitch, pause and resume, live pace and slip count. The screen stays on for the whole pitch, and while you get ready or read your feedback, until you've been away for five minutes. (On a computer, its own sleep settings apply.)
- **Feedback every time.** Pace, clarity, structure, persuasion, delivery and timing, plus one thing to fix and a drill for it. Every "uhh", filler, restart and long silence is listed with its time, so you can tap it and hear it.
- **History.** Every pitch, score and recording, with your trend over time.

Speech recognition, scoring and storage all happen on the device. Gemini is optional and only used when you ask. For feedback it gets the transcript, topic, timing and slip counts, in a live Q&A the topic and the words of the conversation, and for new topics only the kind of pitch and the subject you type. With a free key, Google may use what you send to improve its products.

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

> The iPhone app is on pause, so new releases have no `quick-pitch.ipa`. The last one is in [version 1.0.4](https://github.com/JasperRosales/quick-pitch.io/releases/tag/v1.0.4). You can still build it yourself on a Mac.

Apple only runs apps that are signed for a person's own phone, or that come from the App Store. So `quick-pitch.ipa` is unsigned, and you sign it with your own Apple ID as you install it. It needs iOS 15 or newer and a Windows or Mac computer.

1. On the computer, download `quick-pitch.ipa` from [version 1.0.4](https://github.com/JasperRosales/quick-pitch.io/releases/tag/v1.0.4).
2. Install [Sideloadly](https://sideloadly.io) or [AltStore](https://altstore.io). They are made by other people, not by Apple or this project, and they sign in with your Apple ID, so you may prefer to use a spare one.
3. Connect the iPhone with a cable, open the `.ipa` in that program and sign in.
4. On the iPhone, open Settings, then General, then VPN & Device Management, and trust your Apple ID. On iOS 16 or newer, also turn on Developer Mode in Settings, under Privacy & Security.

With a free Apple ID, [Apple makes the app stop opening after 7 days](https://developer.apple.com/support/compare-memberships/). Install it again to carry on. The Apple Developer Program, $99 a year, removes that limit and is the only way onto TestFlight and the App Store.

## Releases

Every push to `main` that changes the app runs the tests, builds the Android app and publishes it as a new release. The latest one is always at [releases/latest](https://github.com/JasperRosales/quick-pitch.io/releases/latest). The workflow is `.github/workflows/android-release.yml`, and you can also start it by hand from the Actions tab, where it is called **Release**. The iPhone part, `iphone.yml` next to it, is on pause: nothing starts it except you, by hand from the Actions tab. To bring it back, uncomment `push` in that file and everything marked "iPhone" in `android-release.yml`.

### The beta

New things go to the `beta` branch first. Every push there that changes the app publishes a test version for Android, called **Quick Pitch Beta**, as a pre-release on the [Releases page](https://github.com/JasperRosales/quick-pitch.io/releases). The workflow is `.github/workflows/beta.yml`.

It's an app of its own, with a purple icon and its own pitches, so it can sit next to the real one. It offers newer betas with the same one-tap update, and never moves to a normal release. The website and the real app don't see betas. When a beta is good, merge `beta` into `main`.

### How updates reach people

- **Android, from GitHub:** when a newer release is out, a bar on the home screen offers it. One tap downloads the APK, checks it against GitHub's checksum and opens the phone's installer. The first time, Android asks the person to allow installs from Quick Pitch. An APK you build yourself has a different key, so there the bar opens the website instead.
- **Android, from Google Play:** Google updates it. Apps there aren't allowed to update themselves, so that build leaves all of this out. The builds are the `direct` and `play` flavors in `androidApp`, and `beta` is the third.
- **iPhone:** Apple doesn't let an app install anything, so the bar opens the website instead. While the iPhone app is on pause, there is nothing new to offer and no bar.

### The Android signing key

Android only installs an update that has the same key as the version already on the phone. The workflow takes care of this: its first run makes a key, and every later run signs with the same one. There is nothing to set up.

- **Where it is:** in a draft release called `signing-key`, on the repository's Releases page. GitHub shows drafts only to people who can push to the repository. Don't publish it, because that makes the key public.
- **Back it up:** download `release.jks` and `password.txt` from that draft and keep them somewhere private. Never commit them. Without the key, nobody can update the app they have.
- **Put it back, or use your own key:** add two repository secrets, `ANDROID_KEYSTORE` with the text from `base64 -w0 release.jks` and `ANDROID_KEYSTORE_PASSWORD` with the password. The key's alias has to be `quickpitch`. The workflow uses those instead of the draft.

A release stops before it is built if the key is missing, isn't the one that signed the last release, or can be downloaded without signing in. The script is `.github/signing-key.sh`.

### Google Play

Google Play takes an app bundle (`.aab`), not an APK. Every run of the workflow also keeps one: open the run in the Actions tab and download `quick-pitch-google-play` under Artifacts. Each run has a higher version number than the last, which Google Play requires.

To build one yourself, set `ANDROID_KEYSTORE_FILE` and `ANDROID_KEYSTORE_PASSWORD`, then run `./gradlew :androidApp:bundlePlayRelease -PbuildNumber=<a number higher than the last upload>`.

The app and its Google Play listing both link to [PRIVACY.md](../PRIVACY.md). Update it whenever the app starts to store or send something new.

## Layout

| Folder | Contents |
| --- | --- |
| `core` | Modes, scoring, file importers, storage and speech tracking. No UI. |
| `app` | Every screen, plus a thin layer per platform for the microphone, files and playback. |
| `androidApp` | The Android entry point and packaging. |
| `iosApp` | The Xcode project: the iPhone entry point, the speech engine wrapper and a test that runs the whole app. |

### Speech

- **Android** uses [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) with the English community model from [Kroko ASR](https://huggingface.co/Banafo/Kroko-ASR) by Banafo ([CC BY-SA](https://github.com/kroko-ai/kroko-onnx)), unchanged. The model's licence asks for that credit, which the app also gives in Settings. Gradle downloads both from sherpa-onnx's releases and checks them against the hashes in `gradle/verification-metadata.xml`.
- **iPhone, desktop and web** use [Vosk](https://alphacephei.com/vosk/). Its iPhone build comes from the [react-native-vosk](https://github.com/riderodd/react-native-vosk) package, which `iosApp/speech.sh` downloads and checks against a known hash. The model is `../public/model.tar.gz`, the file the original web app uses, so keep it if you remove the Next.js app.

Many accents say v like b, f like p, and th like t or d, so "voting" can come out as "boating" with any engine. `Ear.kt` in `core` puts such words right on every platform, using the topic, the script and a few clues. Its word lists, in `EarWords.kt`, were made from the [CMU Pronouncing Dictionary](https://github.com/cmusphinx/cmudict) and [wordfreq](https://github.com/rspeer/wordfreq).

### How a pitch is judged

Everything the feedback claims has to come from something measured, and says when it happened.

- **Quiet voices are turned up** before the recogniser listens (`Volume` in `Voice.kt`). On 160 recordings of real speakers from [FLEURS](https://huggingface.co/datasets/google/fleurs), that took the Android engine from 13.8% to 9.7% wrong words.
- **"Uhh" is found in the sound itself.** The recogniser drops most of them or turns them into words nobody said. `VoiceMeter` looks for a voice that holds still, following [Goto, Itou and Hayamizu (1999)](https://staff.aist.go.jp/m.goto/PAPER/SIGSLP9907.pdf), and for a voice where there are no words. It found 105 of 110 held sounds in altered recordings of real speakers. In 23 minutes of fluent speech it raised 9 false alarms.
- **Pauses only earn credit at the end of a thought.** `Slips.kt` counts a pause next to an "uhh", inside a restart or after a word like "the" as getting stuck. A pause elsewhere in a sentence earns nothing and costs nothing.
- **Restarts count, emphasis doesn't.** "It will, it will" is a slip. "Very, very" and "day after day" aren't.
- **Doubt goes to the speaker.** A word the engine was only guessing at is faded in the transcript and never held against anyone. If more than a third are guesses, or almost nothing was heard, only the timing is scored.
- **Gemini has to quote.** It gets the measured numbers and a fixed scoring scale, and it is told not to judge a voice it can't hear. The app removes any quote that isn't in the transcript.

To add or change random topics, edit [`topics.md`](../topics.md) on `main`. That doesn't start a release. The app looks for a new list each time it starts, and when you come back to it after six hours. The topics in `Modes.kt` are for people who have never been online.

To add a mode, add an entry to `core/src/commonMain/kotlin/io/quickpitch/core/Modes.kt`. Everything else picks it up. To give it its own look, add a colour to `skins`, an outfit in `outfitOf`, and a scene and small icon in `Scenes.kt`.

## Limits

- The speech model understands English only.
- Structure is judged by listening for typical phrases, so an unusual wording can be missed.
- Sound-alike words are only put right when the topic, the script or a clue points to the other one, so some still slip through.
- Short "uh"s, under about a third of a second, are mostly missed, and so are restarts that the recogniser garbles. Treat the slip count as a minimum.
- Now and then a drawn-out word is taken for an "uhh". Tap its time to check.
- The web version doesn't listen for "uhh"s or turn up quiet voices yet.
- iPhone and desktop write no punctuation, so there the feedback says less about where pauses fell.
- Slides show their text and notes, not their pictures.
- Google Play takes an app bundle, not an APK. Build one with `./gradlew :androidApp:bundlePlayRelease`.
