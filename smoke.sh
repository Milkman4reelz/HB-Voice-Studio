set -euo pipefail
pkg=com.hb.voice.studio
adb install "$RUNNER_TEMP/previous.apk"
adb shell pm grant "$pkg" android.permission.RECORD_AUDIO
adb shell dumpsys package "$pkg" > "$RUNNER_TEMP/old.txt"
adb install -r "$RUNNER_TEMP/current.apk"
adb shell dumpsys package "$pkg" > "$RUNNER_TEMP/new.txt"
for name in old new; do
  grep -F 'android.permission.RECORD_AUDIO: granted=true' "$RUNNER_TEMP/$name.txt"
  grep 'firstInstallTime=' "$RUNNER_TEMP/$name.txt" > "$RUNNER_TEMP/$name.time"
  grep 'versionCode=' "$RUNNER_TEMP/$name.txt"
done
cmp "$RUNNER_TEMP/old.time" "$RUNNER_TEMP/new.time"
grep -F "versionCode=$((1000 + 2 * GITHUB_RUN_NUMBER)) " "$RUNNER_TEMP/new.txt"
adb shell am start -W -n "$pkg/com.hb.voice.MainActivity"
sleep 2
adb shell pidof "$pkg"
echo HB_UPDATE_OK
adb shell am force-stop "$pkg"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am start -W -n com.hb.voice/.MainActivity
sleep 2
adb shell pidof com.hb.voice
adb logcat -c
adb shell am instrument -w com.hb.voice.test/com.hb.voice.RenderTest | tee result.txt
adb logcat -d -s HBTest AndroidRuntime libc DEBUG sherpa-onnx | tail -100
grep 'HB_AUDIO_OK' result.txt
