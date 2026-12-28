set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am start -W -n com.hb.voice/.MainActivity
sleep 2
adb shell pidof com.hb.voice
adb logcat -c
adb shell am instrument -w com.hb.voice.test/com.hb.voice.RenderTest | tee result.txt
adb logcat -d -s HBTest AndroidRuntime libc DEBUG sherpa-onnx | tail -100
grep 'HB_AUDIO_OK' result.txt
