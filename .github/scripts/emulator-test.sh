#!/usr/bin/env bash
# Sprawdza na emulatorze to, czego nie widać w testach jednostkowych: okno nad paskiem stanu,
# obszar dotyku, otwieranie powiadomień, alarm minutnika i brak awarii.
set -u
APK="$1"
PKG=com.pixelisland.app
OUT=emulator-out
mkdir -p "$OUT"
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=1; }
check() { if eval "$2"; then pass "$1"; else fail "$1"; fi; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
resumed() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
island_window() { adb shell dumpsys window windows | grep -A40 "Window #.*PixelIsland}"; }
wait_for() { for _ in $(seq 1 "$2"); do eval "$1" && return 0; sleep 1; done; return 1; }

adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.hole
sleep 4
adb logcat -c

echo "== Instalacja i zgody"
adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener $PKG/$PKG.MediaNotificationListener
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.IslandAccessibilityService
adb shell settings put secure accessibility_enabled 1
check "okno wyspy istnieje" "wait_for 'adb shell dumpsys window windows | grep -q \"PixelIsland}\"' 20"
sleep 2
adb shell dumpsys window windows | grep -A25 "PixelIsland}" | grep -E "ty=|Requested|frame=|touchable" | head -8
adb shell dumpsys display | grep -m1 -oE "DisplayCutout\{[^}]*boundingRect=\{[^}]*\}" || true
shot 01-spoczynek

SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
DENSITY=$(adb shell wm density | grep -oE '[0-9]+' | tail -1)
CX=$((W / 2))
# Środek zwiniętej wyspy: 17 dp pod jej górną krawędzią, a ta jest przy samej górze ekranu.
CY=$((24 * DENSITY / 160))

echo "== Otwieranie i zamykanie"
adb shell input tap $CX $CY; sleep 2; shot 02-panel
adb shell input tap $CX $((H * 3 / 4)); sleep 2; shot 03-zamkniety-dotknieciem-obok

echo "== Dotyk obok zwiniętej wyspy trafia do aplikacji"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3; shot 04-aplikacja
adb shell input swipe $((W / 6)) 5 $((W / 6)) $((H / 2)) 300; sleep 2
check "pasek stanu nadal da się rozwinąć" "adb shell dumpsys window | grep -E 'mCurrentFocus' | grep -q NotificationShade"
adb shell cmd statusbar collapse; sleep 1

echo "== Powiadomienie i jego otwarcie"
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell "cmd notification post -S messaging --conversation 'Ania' --message 'Ania:Hej, będę za 10 minut' -c activity -a android.settings.SETTINGS wiadomosc 'Hej'" || true
adb shell "cmd notification post -t 'Ania' -c 'activity -a android.settings.SETTINGS' test1 'Hej, bede za 10 minut'" || true
sleep 2; shot 05-powiadomienie
adb shell input tap $CX $((62 * DENSITY / 160)); sleep 3
echo "na wierzchu: $(resumed)"
check "dotknięcie powiadomienia otwiera aplikację" "resumed | grep -qi settings"
shot 06-po-otwarciu

echo "== Ekrany aplikacji"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 2
TAB_Y=$((H - 60 * DENSITY / 160))
adb shell input tap $((W * 3 / 8)) $TAB_Y; sleep 2; shot 07-powiadomienia
adb shell input tap $((W * 5 / 8)) $TAB_Y; sleep 2; shot 08-wyglad
adb shell input tap $((W * 7 / 8)) $TAB_Y; sleep 2; shot 09-czas

echo "== Minutnik przy zgaszonym ekranie"
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell input tap $CX $CY; sleep 2
# Pierwszy przycisk szybkiego minutnika (1 min)
adb shell input tap $((60 * DENSITY / 160)) $((105 * DENSITY / 160)); sleep 2; shot 10-minutnik
adb shell input tap $CX $((H * 3 / 4)); sleep 1; shot 11-minutnik-zwiniety
adb shell input keyevent KEYCODE_SLEEP
check "alarm zadzwonił przy zgaszonym ekranie" "wait_for 'adb shell dumpsys notification --noredact | grep -q \"pkg=$PKG.*id=9002\\|NotificationRecord.*$PKG.*9002\"' 80"
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 2; shot 12-koniec-czasu
adb shell input tap $CX $CY; sleep 2
check "dotknięcie wyspy wyłącza alarm" "! adb shell dumpsys notification --noredact | grep -q 'NotificationRecord.*$PKG.*9002'"

echo "== Orientacja pozioma"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
check "w poziomie wyspy nie ma" "! adb shell dumpsys window windows | grep -q 'PixelIsland}'"
adb shell settings put system user_rotation 0; sleep 3
check "po powrocie wyspa wraca" "adb shell dumpsys window windows | grep -q 'PixelIsland}'"

echo "== Awarie"
adb logcat -d > "$OUT/logcat.txt"
grep -A12 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -B2 -A10 "$PKG" | head -40
check "brak awarii aplikacji" "! grep -A3 'FATAL EXCEPTION' '$OUT/logcat.txt' | grep -q '$PKG'"

# Zmniejszone zrzuty w logu, żeby dało się je obejrzeć bez pobierania artefaktu.
python3 -m pip install --quiet pillow >/dev/null 2>&1 || true
python3 - "$OUT" <<'PY'
import base64, io, pathlib, sys
from PIL import Image
for path in sorted(pathlib.Path(sys.argv[1]).glob("*.png")):
    image = Image.open(path).convert("RGB")
    image.thumbnail((540, 1200))
    buffer = io.BytesIO()
    image.save(buffer, "JPEG", quality=72)
    data = base64.b64encode(buffer.getvalue()).decode()
    print(f"IMG-BEGIN {path.stem}")
    for start in range(0, len(data), 4000):
        print("IMG " + data[start:start + 4000])
    print("IMG-END")
PY
exit $FAILED
