#!/usr/bin/env bash
# Sprawdza na emulatorze to, czego nie widać w testach jednostkowych: okno nad paskiem stanu,
# obszar dotyku, otwieranie powiadomień, rozmowy, muzykę, alarm minutnika i brak awarii.
# Powiadomienia wysyła :testsender, bo konsola nie może tworzyć odnośników do aplikacji.
set -u
APK="$1"
SENDER="$2"
PKG=com.pixelisland.app
TEST=com.pixelisland.testsender
OUT=emulator-out
mkdir -p "$OUT"
FAILED=0
STEP=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=1; }
check() { if eval "$2"; then pass "$1"; else fail "$1"; fi; }
wait_for() { for _ in $(seq 1 "$2"); do eval "$1" && return 0; sleep 1; done; return 1; }
shot() { STEP=$((STEP + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $STEP)-$1.png"; }
px() { echo $(($1 * DENSITY / 160)); }
tap() { adb shell input tap "$(px "$1")" "$(px "$2")"; sleep 3; }
tap_island() { adb shell input tap $((W / 2)) "$(px 24)"; sleep 3; }
tap_outside() { adb shell input tap $((W / 2)) $((H * 3 / 4)); sleep 3; }
send() { adb shell am broadcast -f 32 -n $TEST/.SendReceiver --es kind "$1" >/dev/null; }
sent() { adb logcat -d -s TestSender | grep -q "$1"; }
resumed() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
island_exists() { adb shell dumpsys window windows | grep -q "PixelIsland}"; }
# Szerokość obszaru, który odbiera dotyk: po niej widać, czy wyspa jest zwinięta.
touch_width() {
  adb shell dumpsys window windows | grep -A25 "PixelIsland}" | grep -m1 -oE "SkRegion\(\([0-9,]+" |
    grep -oE "[0-9,]+$" | awk -F, '{print $3 - $1}'
}
is_collapsed() { [ "$(touch_width)" -lt "$(px 120)" ]; }
is_wide() { [ "$(touch_width)" -gt "$(px 260)" ]; }

adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.hole
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
DENSITY=$(adb shell wm density | grep -oE '[0-9]+' | tail -1)
echo "ekran ${W}x${H}, gęstość $DENSITY, Android $(adb shell getprop ro.build.version.release)"

echo "== Instalacja i zgody"
adb install -r "$SENDER" >/dev/null
adb install -r "$APK"
adb shell pm grant $TEST android.permission.POST_NOTIFICATIONS
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener $PKG/$PKG.MediaNotificationListener
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.IslandAccessibilityService
adb shell settings put secure accessibility_enabled 1
check "okno wyspy istnieje" "wait_for island_exists 30"
# Emulator tuż po starcie jest bardzo wolny.
sleep 25
shot spoczynek
check "zwinięta wyspa odbiera dotyk tylko na sobie" "is_collapsed"

cutout_info() {
  echo "-- dane o aparacie ($1)"
  adb shell dumpsys display | grep -m2 -oE "DisplayCutout\{.{0,900}" | cut -c1-900
  adb shell cmd overlay list | grep -iE "cutout.*" | grep "\[x\]"
  adb shell getprop ro.product.model
  adb logcat -d -s PixelIsland | tail -4
}
cutout_info start

echo "== Otwieranie i zamykanie"
tap_island; shot panel
check "dotknięcie otwiera panel" "is_wide"
tap_outside
check "dotknięcie obok zamyka panel" "wait_for is_collapsed 5"

echo "== Dotyk obok wyspy trafia do systemu"
adb shell input swipe $((W / 6)) 5 $((W / 6)) $((H / 2)) 400
check "pasek stanu nadal da się rozwinąć" "wait_for 'adb shell dumpsys window | grep mCurrentFocus | grep -q NotificationShade' 6"
adb shell cmd statusbar collapse; sleep 2

echo "== Wiadomość"
send message; sleep 2
check "wiadomość pojawia się na wyspie" "is_wide"
send clear; sleep 2
send message; sleep 2; shot wiadomosc
send clear; sleep 2
# Komunikat znika po 6 s, a zrzut ekranu na emulatorze trwa długo, więc dotykamy od razu.
send message; sleep 2
tap 205 70; shot po-otwarciu
echo "na wierzchu: $(resumed)"
check "dotknięcie otwiera aplikację nadawcy" "resumed | grep -q $TEST"
check "otwarte powiadomienie znika z listy" "! adb shell dumpsys notification | grep -q 'NotificationRecord.*$TEST.*id=1 '"
adb shell input keyevent KEYCODE_HOME; sleep 2
send message; sleep 2
tap 120 125
check "przycisk z powiadomienia działa" "wait_for 'sent kind=read' 12"
send clear; sleep 2

echo "== Rozmowy"
send call; sleep 3; shot dzwoni
tap 349 73
check "odebranie rozmowy" "wait_for 'sent kind=answered' 12"
send clear; sleep 2
check "po rozmowie wyspa się zwija" "wait_for is_collapsed 8"
send missed; sleep 3; shot nieodebrane
sleep 5
check "nieodebrane połączenie nie udaje rozmowy" "wait_for is_collapsed 6"
send clear; sleep 2

echo "== Pasek postępu"
send progress; sleep 3
check "pobieranie pliku nie wyskakuje na wyspie" "is_collapsed"
send clear

echo "== Nawigacja"
send navigation; sleep 3; shot nawigacja; sleep 5; shot nawigacja-zwinieta
send clear; sleep 2

echo "== Muzyka"
send music; sleep 4; shot muzyka
tap_island; shot muzyka-panel
tap 205 197
check "pauza z wyspy" "wait_for 'sent action=state:2' 12"
tap 289 135
check "przewijanie utworu z wyspy" "wait_for 'sent action=seek' 12"
shot muzyka-po-przewinieciu
tap_outside
send clear; sleep 2

echo "== Ekrany aplikacji"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4; shot aplikacja
TAB_Y=$((H - $(px 60)))
for tab in 3-powiadomienia 5-wyglad 7-czas; do
  adb shell input tap $((W * ${tab%%-*} / 8)) $TAB_Y; sleep 3; shot "${tab#*-}"
done

echo "== Orientacja pozioma"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 4
shot poziomo
check "w poziomie wyspy nie ma" "! island_exists"
adb shell settings put system user_rotation 0; sleep 4
check "po powrocie wyspa wraca" "island_exists"
cutout_info "po obrocie"

echo "== Minutnik przy zgaszonym ekranie"
adb shell input keyevent KEYCODE_HOME; sleep 2
tap_island
tap 60 105; shot minutnik
tap_outside; shot minutnik-zwiniety
adb shell input keyevent KEYCODE_SLEEP
check "alarm dzwoni przy zgaszonym ekranie" "wait_for 'adb shell dumpsys notification | grep -q \"NotificationRecord.*$PKG.*id=9002\"' 80"
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 4; shot koniec-czasu
tap_island
check "dotknięcie wyspy wyłącza alarm" "! adb shell dumpsys notification | grep -q 'NotificationRecord.*$PKG.*id=9002'"

echo "== Awarie"
adb logcat -d > "$OUT/logcat.txt"
grep -A14 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -A14 "Process: $PKG" | head -40
check "brak awarii aplikacji" "! grep -A3 'FATAL EXCEPTION' '$OUT/logcat.txt' | grep -q 'Process: $PKG'"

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
