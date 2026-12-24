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
# A slow virtual phone covers the screen with "isn't responding" about its own launcher.
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_HOME
sleep 5
adb logcat -G 8M || true
adb logcat -c || true
RUN="adb shell am instrument -w"
ON=com.obboy.keyboard.test/androidx.test.runner.AndroidJUnitRunner
$RUN -e class com.obboy.keyboard.TypingTest $ON | tee phone-test.txt
rm -rf phone-shots
adb pull /sdcard/Android/data/com.obboy.keyboard/files/shots phone-shots || true
if ! grep -q "^OK (" phone-test.txt; then
    # What the system says about the failure. The app itself logs nothing.
    adb logcat -d -b crash | tail -60
    adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp|isKeyguardShowing" || true
    adb shell uiautomator dump /sdcard/ui.xml && adb shell cat /sdcard/ui.xml | grep -oE '(text|package)="[^"]+"' | sort | uniq -c | head -30
    adb logcat -d | grep -iE "InputMethod|ImeTracker|obboy|ANR in" | grep -v UiDevice | tail -60
    echo "The first minute:"
    adb logcat -d | grep -E "TestRunner: |ANR in|ImeTracker|Input dispatching|Skipped [0-9]+ frames|Dropp|untrusted|Displayed" | head -80
    adb shell dumpsys input_method | grep -iE "mCurId|mSelectedMethodId|mShowRequested|mInputShown|HardKeyboard|mLastImeTargetWindow" | head -20
    mkdir -p phone-shots && adb exec-out screencap -p > phone-shots/failed.png
fi
grep -q "^OK (" phone-test.txt || exit 1

# Trying to break it, and measuring. Update and restart in between: what was learnt must stay.
REVIEW=com.obboy.keyboard.ReviewTest
$RUN -e class "$REVIEW#openedAgainAndAgain,$REVIEW#tenThousandTouches,$REVIEW#timesAndMemory,$REVIEW#teach" $ON | tee phone-review.txt
# As in real life, without the test runner, which stops the app by force: does one tap open the keyboard?
shown_text() {
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null
    adb shell cat /sdcard/ui.xml | grep -oE '<node [^>]*resource-id="com.obboy.keyboard:id/try_here"' | grep -oE ' text="[^"]*"' || true
}
# Then one tap in the middle of the keys: does a letter come?
one_key() {
    local size before after
    sleep 3
    size=$(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+')
    before=$(shown_text)
    adb shell input tap $((${size%x*} / 2)) $((${size#*x} * 8 / 10))
    sleep 2
    after=$(shown_text)
    if [ -n "$after" ] && [ "$before" != "$after" ]; then echo "REVIEW $1: and a key gave a letter" | tee -a phone-review.txt
    else echo "REVIEW $1: A KEY GAVE NO LETTER" | tee -a phone-review.txt; mkdir -p phone-shots; adb exec-out screencap -p > "phone-shots/no-letter-${1// /-}.png"; fi
}
# What the review tests saw when something went wrong.
seen() { mkdir -p phone-shots; adb exec-out run-as com.obboy.keyboard sh -c "cd files && tar c review-*.png" > phone-shots/review.tar 2>/dev/null || true; }
trap '[ -s phone-shots/review.tar ] || seen' EXIT
one_tap() {
    adb shell am start -W -n com.obboy.keyboard/.MainActivity >/dev/null
    sleep 4
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null
    local box x y x1 y1 x2 y2 i
    box=$(adb shell cat /sdcard/ui.xml | grep -oE 'resource-id="com.obboy.keyboard:id/try_here"[^>]*bounds="[^"]+"' | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ') || true
    [ -n "$box" ] || { echo "REVIEW $1: the field was not found on the screen" | tee -a phone-review.txt; return; }
    read -r x1 y1 x2 y2 <<<"$box"
    x=$(((x1 + x2) / 2)) y=$(((y1 + y2) / 2))
    if adb shell dumpsys input_method | grep -q "mInputShown=true"; then echo "REVIEW $1: the keyboard was open before the tap" | tee -a phone-review.txt; fi
    adb shell input tap "$x" "$y"
    for i in $(seq 40); do
        if adb shell dumpsys input_method | grep -q "mInputShown=true"; then echo "REVIEW $1: one tap opened the keyboard, seen at look $i" | tee -a phone-review.txt; one_key "$1"; return; fi
        sleep .25
    done
    echo "REVIEW $1: ONE TAP DID NOT OPEN THE KEYBOARD" | tee -a phone-review.txt
    adb shell dumpsys input_method | grep -E "mCurMethodId|mSelectedMethodId|mHaveConnection|mShowRequested|mInputShown|mIsInputViewShown" | head -12 || true
}
one_tap "before the update"
adb shell input keyevent KEYCODE_HOME
adb install -r app/build/outputs/apk/debug/app-debug.apk
one_tap "after an update"
crashed() { adb logcat -d -b crash | grep -q com.obboy.keyboard && adb logcat -d -b crash | tail -60; }
if crashed; then exit 1; fi
adb reboot
timeout 60 adb wait-for-disconnect || true
adb wait-for-device
for _ in $(seq 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
sleep 15
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
one_tap "after a restart"
$RUN -e class "$REVIEW#remember" $ON | tee -a phone-review.txt
if crashed; then exit 1; fi
seen

# The numbers that count come from a build like the one people get, not from the slower debug build.
./gradlew --quiet -Pmeasure assembleMeasure assembleMeasureAndroidTest
adb install -r app/build/outputs/apk/measure/app-measure.apk
adb install -r app/build/outputs/apk/androidTest/measure/app-measure-androidTest.apk
adb shell cmd package compile -m speed -f com.obboy.keyboard
echo "MEASURED ON A RELEASE-LIKE BUILD" | tee -a phone-review.txt
$RUN -e class "$REVIEW#timesAndMemory" $ON | tee -a phone-review.txt
[ "$(grep -c "^OK (" phone-review.txt)" = 3 ]
