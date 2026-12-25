#!/usr/bin/env bash
# Runs one test of TypingTest several times on the connected phone. TEST is its name, TIMES how often.
set -euo pipefail
cd "$(dirname "$0")/../android"
[[ "$TEST" =~ ^[A-Za-z]+$ && "$TIMES" =~ ^[0-9]+$ ]]
./gradlew --quiet assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
bad=0
for i in $(seq "$TIMES"); do
    echo "Time $i"
    adb shell am instrument -w -e class "com.obboy.keyboard.TypingTest#$TEST" com.obboy.keyboard.test/androidx.test.runner.AndroidJUnitRunner | tee once.txt
    grep -q "^OK (" once.txt || bad=$((bad + 1))
    # Why the field did not answer, if it did not. Android writes no text there.
    adb logcat -d | grep -E "InputConnection" | grep -v UiDevice | tail -12 || true
    adb logcat -c || true
done
echo "$bad of $TIMES failed"
[ "$bad" = 0 ]
