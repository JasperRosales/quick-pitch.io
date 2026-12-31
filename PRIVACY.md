# Quick Pitch privacy policy

Last updated: 31 December 2026

This policy covers the Quick Pitch app for Android, iPhone, desktop and web, made by the developer of [quick-pitch.io](https://github.com/JasperRosales/quick-pitch.io).

Quick Pitch has no accounts, no ads and no analytics. The developer doesn't receive any of your data.

## What stays on your device

- **Your voice.** The app uses the microphone only while you pitch or answer. Speech is turned into text on your device. Recordings are saved in the app's own storage so you can listen back, and you can turn that off in Settings.
- **Your pitches.** Transcripts, conversations, scores and history.
- **Your materials.** Scripts, slides and documents you import.
- **Your settings.** This includes your Gemini key, if you add one.

These are left out of your phone's system backup, so they aren't copied to your Google account or iCloud.

## What is sent, and when

Nothing about you or your pitches is sent unless you use Gemini, which is optional.

- When you connect a Gemini key, the app sends that key to Google to check that it works.
- When you tap **Ask Gemini for a second opinion**, the app sends Google the transcript of that pitch, its topic and mode, the side you argued in a debate, and your timing, pace, and how many filler words and restarts were counted. Your recording is never sent.
- If you choose **Gemini** for the replies in a **Live Q&A**, the app sends Google the topic, the mode, the side you argue in a debate, and the words of the conversation so far, each time the partner is about to reply. Your recording is never sent. Otherwise your device works out the replies by itself and nothing is sent.
- When you ask Gemini to write topics, the app sends Google the kind of pitch, the subject you typed, if any, and a few of the app's own topics as examples. Nothing from your pitches is sent.

This goes straight from your device to Google over an encrypted connection, using your own key. Google handles it under the [Gemini API terms](https://ai.google.dev/gemini-api/terms) and [Google's privacy policy](https://policies.google.com/privacy). With a free key, Google may use what you send to improve its products, and people may review it, so don't include anything confidential.

While you connect Gemini, the app reads your clipboard to find the key you copied. It looks only after you've tapped **Get my free key** or **Paste my key**, and it ignores anything that doesn't look like a key. An iPhone asks you before it lets the app look.

The Android version you download from the website and the iPhone version ask GitHub for the newest version number, so they can offer you an update. If you tap **Update**, the Android app downloads it from GitHub. GitHub can see ordinary visit details such as your IP address, but nothing about you or your pitches. The Google Play version doesn't do this.

Every version also downloads the list of random topics from GitHub now and then. GitHub can see the same visit details, but nothing about you, the topics you get or your pitches.

If you use the web version, the site that hosts it can see ordinary visit details such as your IP address.

## Keeping and deleting

Everything stays on your device until you delete it. You can delete any pitch or material in the app, and disconnect Gemini in Settings. To remove everything, uninstall the app. On the web, clear the site's data in your browser.

## Children

Quick Pitch isn't aimed at children, and Google requires Gemini API users to be 18 or older.

## Changes and contact

Changes to this policy are published on this page. For questions, [open an issue](https://github.com/JasperRosales/quick-pitch.io/issues) or use the developer email on the app's Google Play page.
