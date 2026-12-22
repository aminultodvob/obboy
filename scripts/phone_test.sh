#!/usr/bin/env bash
# Runs the typing tests on the connected phone or emulator and fetches the screenshots.
# Installs by hand: Gradle would uninstall the app, and the screenshots with it.
set -euo pipefail
cd "$(dirname "$0")/../android"
./gradlew --quiet assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.obboy.keyboard.test/androidx.test.runner.AndroidJUnitRunner | tee phone-test.txt
rm -rf phone-shots
adb pull /sdcard/Android/data/com.obboy.keyboard/files/shots phone-shots || true
grep -q "^OK (" phone-test.txt
