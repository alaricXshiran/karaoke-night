# Micaroki

Sing over YouTube with the phone as your mic. YouTube plays through a Bluetooth speaker, a floating
button sits on top of it, and your voice goes to the same speaker. Android 10 or newer. No internet
permission, no recording, about 1 MB.

The app name is set in one place, `android:label` in `AndroidManifest.xml`. The Play Store documents repeat it.

## Build
Open the folder in Android Studio and press Run, or `gradlew assembleRelease` (needs Android SDK 36,
NDK 28.2.13676358 and CMake 3.22.1).

## Tests
- `gradlew testDebugUnitTest`: app behaviour
- `sh tests/run_audio_tests.sh`: voice filter and delay measurement (Linux or WSL)
- `python tests/play_store_docs_test.py`: Play Store documents match the app

## How it works
- `cpp/engine.cpp` reads the phone's own mic and plays to the media output with AAudio. It never uses
  call audio, so the speaker stays in music quality, and never asks for audio focus, so YouTube keeps playing.
- `cpp/voice_dsp.h` is the voice chain: a gate that ignores sound quieter than a close voice,
  a voice filter steered by RNNoise, volume, echo effect and limiter. It adds no delay of its own.
- `MicService` keeps it running behind YouTube. The voice stays off until an external speaker is connected.

RNNoise is by Xiph.Org, BSD licence (`app/src/main/assets/rnnoise-license.txt`).
