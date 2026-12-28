# HB Voice Studio • Android 1.0 beta

On-device English narration for 64-bit ARM Android 8+ and x86_64 emulators. No account, API key, paid service or desktop server. The app has no INTERNET permission. Allow at least 1 GB free for installation, unpacking and working files.

## First take

1. Type up to 600 characters and select a Kokoro voice. Start with a single sentence.
2. Select a delivery preset. It adjusts tempo and pitch together. The sliders apply additional changes. A semitone is marked “st”.
3. Tap **Generate speech**. The first render unpacks the chosen model. The result plays automatically while the studio is in front.
4. Replay or save the last completed take as mono 16-bit WAV or 96 kbps MP3 before leaving. Changes to settings apply on the next render. The editor keeps the last script locally. Clear the field and leave the app to clear the draft.

For a reference voice select **Clone from recording** at the end of the voice menu. Confirm permission and choose a clean 3–10 second clip of one speaker. Try a 16-bit WAV, MP3 or M4A supported by the device. Only the first ten seconds are read into memory for Pocket TTS. Choose another voice to drop the reference. Results depend on the clip. Identify synthetic speech when sharing it.

**Android device voices** opens the previous system TTS screen with WAV export. It depends on installed offline Android voices. The separate historical Python service under studio/ is optional and unused.

## Build and checks

From the repository root with Bash, zip, tar, curl, Java 17, Android SDK 35 and Gradle 8.9, run `bash prepare.sh` and `gradle assembleDebug`. CI verifies the debug signature and uploads the APK before running the emulator. Check the emulator step separately. Fresh CI runners generate different debug signing keys. Export takes before removing an earlier build. Use a stable private release key for distribution.

## Dependencies

- [Sherpa ONNX 1.12.35](https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.35), [model packs](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models) for Kokoro English v0.19 with eSpeak NG data and Pocket TTS int8. The packs include their license files. Pocket TTS weights by [Kyutai](https://huggingface.co/kyutai/pocket-tts) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), [ONNX conversion](https://github.com/KevinAHM/pocket-tts-onnx-export) and int8 packaging via Sherpa. HB repacks the downloads without example recordings.
- [Sonic](https://github.com/waywardgeek/sonic) by Bill Cox, Apache 2.0.
- [LameAndroid](https://github.com/qiujuer/LameAndroid) native libraries and [LAME](https://lame.sourceforge.io/) MP3 encoder. The app uses a separate Java binding. Review dependencies and redistribution obligations before public distribution.
