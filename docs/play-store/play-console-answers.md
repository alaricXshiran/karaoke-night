# Play Console answers

These answers describe Micaroki as it is now: offline and without ads. `tests/play_store_docs_test.py` compares them with the app's code. Rules were read on Google's own pages in December 2026; each one is linked.

## App facts

| Fact | Value |
|---|---|
| Package name | app.micaroki |
| Minimum Android | API 29 |
| Target Android | API 36 |

The package name cannot be changed after the first upload. New apps must [target API 36](https://developer.android.com/google/play/requirements/target-sdk), which Micaroki does.

## Permissions

| Permission | Why the app needs it |
|---|---|
| RECORD_AUDIO | Hears the singer after they start the mic |
| SYSTEM_ALERT_WINDOW | Shows the floating controls over another app |
| FOREGROUND_SERVICE | Keeps the live mic running while another app is on screen |
| FOREGROUND_SERVICE_MICROPHONE | The matching type for a service that uses the mic |
| POST_NOTIFICATIONS | Shows that the mic is on, with a Stop button |

## Foreground service declaration

Google asks for a [description, the effect of an interruption, and a video](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en) for each type.

- **Type:** microphone
- **Use case:** pick the microphone or audio input option. If none fits, enter "Live karaoke microphone".
- **What it does:** "The user taps Start the mic. Micaroki then plays their voice live through the connected speaker while they read lyrics in another app. Audio is processed in memory on the device and is never saved or sent. A notification is shown the whole time and has a Stop button."
- **If it is delayed or interrupted:** "The singer's voice cuts out in the middle of a song. The feature is live, so it cannot be postponed."
- **Video link:** [[FGS_VIDEO_URL]]

Video to film on a real phone, about 30 seconds: open Micaroki, tap Start the mic, show the notification and the floating button, go to the home screen, sing so that the speaker is heard, then tap Stop in the notification. An unlisted YouTube link works. Leave out copyrighted music.

## App content forms

| Form | Answer |
|---|---|
| Privacy policy | [[PRIVACY_POLICY_URL]]. [Required for every app](https://support.google.com/googleplay/android-developer/answer/9859455?hl=en), on the listing and inside the app. |
| Ads | No, the app does not contain ads |
| App access | All features are available without signing in |
| Target audience | 13 and over. Including younger children brings in the extra Families rules. |
| Content rating | Utility-type app. No violence, sexual content, gambling, drugs, purchases, or chat or sharing between users. |
| Data safety | No, the app does not collect or share any required user data types |
| Advertising ID | No |
| [Financial features](https://support.google.com/googleplay/android-developer/answer/13849271) | None (every app must still answer) |
| [Health](https://support.google.com/googleplay/android-developer/answer/14738291) | "My app doesn't provide any health features" |
| Government app, news app | No |

**Why Data safety is "No":** Google counts data as [collected when the app sends it off the device](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en). Micaroki processes sound on the phone and has no internet access. The voice does travel to the user's own Bluetooth speaker, as with any audio app. Google's page does not mention that case; "No" is our reading of it.

## YouTube

- Micaroki does not use YouTube's API, download anything, block ads, or read or change YouTube's screen. Keep it that way: Play bans apps that [interfere with other apps or break a service's terms](https://support.google.com/googleplay/android-developer/answer/16559646).
- Keep "YouTube" and "YT" out of the app name and icon, and never use the logo. Saying that the app works with YouTube is fine under [YouTube's branding rules](https://developers.google.com/youtube/terms/branding-guidelines?hl=en), which are written for apps that use its API but are a safe guide here.
- [YouTube's terms](https://www.youtube.com/static?template=terms) allow personal use only, so do not advertise Micaroki for bars or public events.

## Before the first upload

1. Publish the two files in `pages/` as web pages. Google wants a public page, not a PDF.
2. Replace every value in double square brackets.
3. Build a signed release bundle (.aab), and back up the upload key and its password outside the repository.
4. Run `python3 tests/play_store_docs_test.py --release`. It fails while any value is missing.
5. If the Play account is personal and was created after 13 November 2023, run a closed test with [at least 12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-GB) before asking for production access.

Google shows a personal account's [developer name, legal name, country and developer email](https://support.google.com/googleplay/android-developer/answer/13628312?hl=en) publicly. An account that earns money also shows its full address, so check this before adding ads.

## When ads are added

Ads change the Ads, Data safety and Advertising ID answers, the privacy policy, and the "offline", "no ads" and "no tracking" lines in the listing. Update these before that version is uploaded. The test fails if internet access or an ad library appears while the documents still say otherwise.
