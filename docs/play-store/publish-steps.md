# Publishing Micaroki on Google Play

Follow these in order. The text for each form is in `store-listing.md` and `play-console-answers.md`.

## 1. Play Console account

Skip this if you already have one.

- [Register](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en) with a Google account. It costs US$25 once, prepaid cards are not accepted, and you must be 18 or older.
- Google checks your identity, and a personal account must also confirm an Android phone through the Play Console mobile app. Start early, as Google does not say how long this takes.

## 2. Put the privacy policy online

Do this after the blanks in `pages/` are filled.

Copy `pages/privacy-policy.html` and `pages/user-agreement.html` into a `micaroki` folder in your existing GitHub Pages site, `alaricxshiran.github.io`, and push. The policy address is then:

`https://alaricxshiran.github.io/micaroki/privacy-policy.html`

Open it in a private browser window to check that anyone can read it. Using that site means this repository does not have to be public.

## 3. Sign the release bundle

Google Play only accepts a signed bundle (.aab). You create and keep the upload key; nobody else should have it.

In a terminal in this folder, with the path of the unsigned bundle at the end:

```
& "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" release\SignRelease.java path\to\micaroki-1.0-unsigned.aab
```

The first run asks you to choose a password and creates the key in `Micaroki-upload-key` in your user folder. Back up that file and its password somewhere safe, and never commit or send them. If you lose the key, Google can [reset an upload key](https://developer.android.com/studio/publish/app-signing), but it takes a request.

The signed bundle appears next to the unsigned one. Warnings about a self-signed certificate or a missing timestamp are normal for Android upload keys.

If Android Studio is installed elsewhere, change the first path. You can also use **Build > Generate Signed Bundle/APK** in Android Studio instead.

## 4. Create the app

In Play Console, choose **Create app** and enter the name, language, app, free, and contact email from `store-listing.md`. Accept the Play App Signing terms, and keep the option where Google generates the app signing key.

## 5. Try it yourself first

Go to **Test and release > Testing > Internal testing**, add your own email under **Testers**, upload the signed bundle and roll it out. This works [before the rest of the setup is finished](https://support.google.com/googleplay/android-developer/answer/9845334?hl=en). Install it from the link and sing a full song with your speaker.

Uploading fixes the package name `app.micaroki` permanently.

## 6. Fill in the store listing and forms

- **Store listing:** text, icon and banner from `store-listing.md` and `graphics/`, plus the screenshots.
- **App content:** every answer is in `play-console-answers.md`, including the microphone declaration and its video.

## 7. Closed test

A personal account created after 13 November 2023 needs [at least 12 testers who stay opted in for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en). Invite 15 to 20, because a tester who leaves restarts their own count.

1. Go to **Test and release > Testing > Closed testing > Manage track > Testers**, add an email list and a feedback email, then roll out the bundle.
2. When Google has approved the release, copy the opt-in link and send it to the testers.
3. Ask them to use it more than once, and keep a note of what they report and what you changed. Google asks about both.

Message for testers:

> Hi! I made Micaroki, an Android app that turns your phone into a karaoke mic for your speaker. Could you help me test it for 14 days? Open this link on your phone, tap to become a tester, and install it: [LINK]. Please try the mic with a speaker, the floating controls and the delay test, then tell me what worked and what didn't. Please stay opted in for the full 14 days. Start with the volume low, as a mic near a speaker can squeal.

## 8. Go live

On the Play Console dashboard, choose **Apply for production** and answer from your real test results. Google usually replies within seven days. Then create a production release with the tested bundle and send it for review.

Release notes for version 1.0:

```
First release. Sing live through your speaker with your phone as the mic, with floating controls, a voice filter and a delay test. Works offline and never records.
```

## For every later version

Raise `versionCode` in `app/build.gradle`, run the tests, sign with the same key, and update these documents if permissions, storage, ads or internet access change.
