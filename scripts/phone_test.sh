#!/usr/bin/env bash
# Runs the typing tests on the connected phone or emulator and fetches the screenshots.
# Installs by hand: Gradle would uninstall the app, and the screenshots with it.
set -euo pipefail
cd "$(dirname "$0")/../android"
./gradlew --quiet assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Virtual phones count the computer's keyboard as attached and may hide ours.
adb shell settings put secure show_ime_with_hard_keyboard 1
adb logcat -c || true
adb shell am instrument -w com.obboy.keyboard.test/androidx.test.runner.AndroidJUnitRunner | tee phone-test.txt
rm -rf phone-shots
adb pull /sdcard/Android/data/com.obboy.keyboard/files/shots phone-shots || true
if ! grep -q "^OK (" phone-test.txt; then
    # What the system says about the failure. The app itself logs nothing.
    adb logcat -d -b crash | tail -60
    adb logcat -d | grep -iE "InputMethod|ImeTracker|obboy" | tail -80
    adb shell dumpsys input_method | grep -iE "mCurId|mSelectedMethodId|mShowRequested|mInputShown|HardKeyboard|mLastImeTargetWindow" | head -20
    mkdir -p phone-shots && adb exec-out screencap -p > phone-shots/failed.png
fi
grep -q "^OK (" phone-test.txt
