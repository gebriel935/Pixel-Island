#!/usr/bin/env bash
set -u
PKG=com.pixelisland.app.debug; C=com.pixelisland.app; TEST=com.pixelisland.testsender
adb install -r testsender/build/outputs/apk/debug/testsender-debug.apk; adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $TEST android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener $PKG/$C.MediaNotificationListener
sleep 15
W=1080; H=2400; D=$(adb shell wm density | grep -oE '[0-9]+' | tail -1)
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local b; b=$(adb shell cat /sdcard/ui.xml | grep -oE "text=\"($1)\"[^>]*bounds=\"[^\"]+\"" | head -1 | grep -oE "[0-9]+" | tail -4 | tr '\n' ' ')
  [ -z "$b" ] && { echo "-- brak: $1"; return 1; }
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 3
}
texts() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -oE ' text="[^"]+"' | tr '\n' ';'; echo; }
send() { adb shell am broadcast -f 32 -n $TEST/.SendReceiver --es kind "$1" >/dev/null; sleep 3; }
imp() { adb shell dumpsys notification | grep -A400 "AppSettings: $TEST " | grep -m1 -oE "mId='tests'.*mImportance=[0-9]" | grep -oE "[0-9]$"; }
echo "== uprawnienie"; adb shell pm list permissions -f | grep -A6 "REQUEST_COMPANION_SELF_MANAGED"
adb shell dumpsys package $PKG | grep -i companion
adb shell pm list features | grep -i companion
echo "== prośba z aplikacji"
adb shell am start -W -n $PKG/$C.MainActivity >/dev/null; sleep 6
adb shell input tap $((W * 3 / 8)) $((H - 60 * D / 160)); sleep 3
tap_text "Ukryj systemowe dymki"; tap_text "Dalej"; sleep 3; texts
adb logcat -d -s PixelIsland | grep -A12 dymki
adb logcat -d | grep -iE "companion|CDM" | tail -15 | cut -c1-250
echo "== zgoda nadana z powłoki, żeby sprawdzić samą zmianę kanału"
adb shell cmd companiondevice associate 0 $PKG 00:11:22:33:44:55; sleep 2
adb shell dumpsys companiondevice | grep -iE "association|pixel" | head
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; adb shell am start -W -n $PKG/$C.MainActivity >/dev/null; sleep 3
adb shell input tap $((W * 3 / 8)) $((H - 60 * D / 160)); sleep 2
tap_text "Ukryj systemowe dymki"; texts
adb shell input keyevent KEYCODE_HOME
echo "przed $(imp)"; send message; sleep 2; send clear; echo "po $(imp)"
adb logcat -d -s PixelIsland | grep -iA12 "dymk" | tail -20
echo "== przełącznik systemu"
adb shell settings get global heads_up_notifications_enabled
adb shell dumpsys notification | grep -i "snooze\|hun" | head -5
exit 0
