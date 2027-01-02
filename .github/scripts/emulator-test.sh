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
# Szybki panel jest zawsze ostatni, więc kilka przesunięć w lewo zawsze do niego prowadzi.
open_quick() { tap_island; for _ in 1 2; do adb shell input swipe "$(px 330)" "$(px 50)" "$(px 120)" "$(px 50)" 200; sleep 2; done; }
tap_outside() { adb shell input tap $((W / 2)) $((H * 3 / 4)); sleep 3; }
send() { adb shell am broadcast -f 32 -n $TEST/.SendReceiver --es kind "$1" >/dev/null; }
sent() { adb logcat -d -s TestSender | grep -q "$1"; }
logged() { adb logcat -d -s PixelIsland | grep -q "$1"; }
swipe() { adb shell input swipe "$(px "$1")" "$(px "$2")" "$(px "$3")" "$(px "$4")" 220; sleep 3; }
is_asleep() { adb shell dumpsys power | grep -qE "mWakefulness=(Asleep|Dozing)"; }
keyboard_shown() { adb shell dumpsys input_method | grep -q "mInputShown=true"; }
resumed() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
island_exists() { adb shell dumpsys window windows | grep -q "PixelIsland}"; }
# Szerokość obszaru, który odbiera dotyk: po niej widać, czy wyspa jest zwinięta.
touch_region() { adb shell dumpsys window windows | grep -A25 "PixelIsland}" | grep -m1 -oE "SkRegion\(.*"; }
has_second_island() { [ "$(touch_region | grep -oE "\([0-9]+,[0-9]+,[0-9]+,[0-9]+\)" | wc -l)" -ge 2 ]; }
touch_width() {
  adb shell dumpsys window windows | grep -A25 "PixelIsland}" | grep -m1 -oE "SkRegion\(\([0-9,]+" |
    grep -oE "[0-9,]+$" | awk -F, '{print $3 - $1}'
}
is_collapsed() { [ "$(touch_width)" -lt "$(px 130)" ]; }
is_grown() { [ "$(touch_width)" -gt "$(px 140)" ]; }
is_wide() { [ "$(touch_width)" -gt "$(px 260)" ]; }

adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
wait_for '[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ]' 120
wait_for 'adb shell dumpsys window | grep mCurrentFocus | grep -qi launcher' 90
sleep 10
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.hole
sleep 6
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
DENSITY=$(adb shell wm density | grep -oE '[0-9]+' | tail -1)
echo "ekran ${W}x${H}, gęstość $DENSITY, Android $(adb shell getprop ro.build.version.release)"

echo "== Instalacja i zgody"
adb install -r "$SENDER" >/dev/null
adb install -r "$APK"
adb shell pm grant $TEST android.permission.POST_NOTIFICATIONS
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener $PKG/$PKG.MediaNotificationListener
# Świeżo uruchomiony system potrafi wyczyścić to ustawienie, zanim zauważy nową aplikację.
for attempt in 1 2 3 4; do
  adb shell settings put secure enabled_accessibility_services $PKG/$PKG.IslandAccessibilityService
  adb shell settings put secure accessibility_enabled 1
  wait_for island_exists 15 && break
  echo "-- próba $attempt: wyspy nie ma"
  adb shell settings get secure enabled_accessibility_services
  adb shell dumpsys accessibility | grep -iE "enabled services|bound services|binding services|crashed services" | cut -c1-300
  adb logcat -d | grep -iE "PixelIsland|IslandAccess|AccessibilityManagerService|AccessibilitySecurity" | tail -15 | cut -c1-260
done
adb shell settings put secure show_ime_with_hard_keyboard 1
check "okno wyspy istnieje" "wait_for island_exists 30"
# Emulator tuż po starcie jest bardzo wolny.
sleep 25
shot spoczynek
check "zwinięta wyspa odbiera dotyk tylko na sobie" "is_collapsed"
echo "obszar dotyku: $(touch_region)"
adb logcat -d -s PixelIsland | tail -4

# Kafelki szybkiego panelu: 6, gdy jest latarka, a 5 bez niej.
if logged "Latarka: poziomy"; then
  TORCH=1; TILE_TIMER=114; TILE_SHOT=236; TILE_LOCK=298
else
  TORCH=0; TILE_TIMER=132; TILE_SHOT=205; TILE_LOCK=279
fi
echo "latarka: $TORCH"

echo "== Otwieranie i zamykanie"
tap_island; shot szybki-panel
check "dotknięcie otwiera panel" "is_wide"
tap_outside
check "dotknięcie obok zamyka panel" "wait_for is_collapsed 5"

echo "== Dotyk obok wyspy trafia do systemu"
shade_open() { adb shell dumpsys window | grep mCurrentFocus | grep -q NotificationShade; }
# Tuż po starcie emulator potrafi zgubić gest, więc próbujemy do trzech razy i mówimy o tym w logu.
SHADE=0
for attempt in 1 2 3; do
  adb shell input swipe $((W / 6)) 5 $((W / 6)) $((H / 2)) 400
  wait_for shade_open 8 && { SHADE=1; break; }
  echo "-- próba $attempt: pasek się nie rozwinął, na wierzchu $(adb shell dumpsys window | grep mCurrentFocus)"
done
check "pasek stanu nadal da się rozwinąć" "[ $SHADE = 1 ]"
adb shell cmd statusbar collapse; sleep 2

echo "== Wiadomość"
send message; sleep 2
check "wiadomość pojawia się na wyspie" "is_wide"
send clear; sleep 2
send message; sleep 2; shot wiadomosc
send clear; sleep 2
# Komunikat znika po 6 s, a zrzut ekranu na emulatorze trwa długo, więc dotykamy od razu.
send message; sleep 2
tap 205 74; shot po-otwarciu
echo "na wierzchu: $(resumed)"
check "dotknięcie otwiera aplikację nadawcy" "resumed | grep -q $TEST"
check "otwarte powiadomienie znika z listy" "! adb shell dumpsys notification | grep -q 'NotificationRecord.*$TEST.*id=1 '"
adb shell input keyevent KEYCODE_HOME; sleep 2
send message; sleep 2
tap 295 136
check "przycisk z powiadomienia działa" "wait_for 'sent kind=read' 12"
send clear; sleep 2

echo "== Powiadomienie wysłane drugi raz"
send message; sleep 1; send repost; sleep 2
tap 205 74; shot po-powtorce
check "dotknięcie nadal otwiera treść" "resumed | grep -q $TEST"
adb shell input keyevent KEYCODE_HOME; sleep 2; send clear; sleep 2

echo "== Odkładanie i kilka powiadomień"
active_key() { adb shell cmd notification list | grep "$TEST|$1|" | tr -d '\r ' | head -1; }
# Osobna rozmowa, bo Android ukrywa też nowe wiadomości w odłożonej, a dalsze testy używają pierwszej.
send later; sleep 2; KEY=$(active_key 8)
tap 359 136; shot odloz-wybor
check "zegar otwiera wybór czasu" "is_wide"
tap 103 136; shot odlozono
check "odłożone powiadomienie znika z telefonu" "wait_for '[ -z \"\$(active_key 8)\" ]' 8"
echo "odłożone: $KEY"; adb shell dumpsys notification | grep -iA6 "snoozed notif" | head -12
send clear; sleep 2
send message; sleep 7; send missed; sleep 8
tap_island; shot dwa-nowsze
adb shell input swipe "$(px 120)" "$(px 50)" "$(px 330)" "$(px 50)" 200; sleep 3; shot dwa-starsze
# Teraz na wierzchu jest starsza wiadomość od Ani, więc dotknięcie otwiera właśnie ją.
tap 205 74; shot dwa-otwarte
check "przesunięcie pokazuje starsze powiadomienie" "! adb shell cmd notification list | grep -q '$TEST|1|'"
adb shell input keyevent KEYCODE_HOME; sleep 1; send clear; sleep 2

echo "== Odpowiadanie z wyspy"
send message; sleep 2
tap 115 136; sleep 2; shot odpowiedz
check "klawiatura się otwiera" "wait_for keyboard_shown 10"
adb shell input text "Juz%sjade"; sleep 2
tap 205 188; sleep 1; shot odpowiedz-wpisana
check "pisanie nie zamyka panelu" "is_wide"
tap 364 188; shot odpowiedz-wyslana
check "odpowiedź dociera do aplikacji" "wait_for 'sent \"odpowiedz=.Juz jade\"' 12"
check "klawiatura wraca do aplikacji pod spodem" "wait_for '! adb shell dumpsys window | grep mCurrentFocus | grep -q PixelIsland' 6"
adb shell input keyevent KEYCODE_HOME; sleep 1
send message; sleep 2
tap 115 136; tap 52 136; shot odpowiedz-podpowiedz
adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2; shot odpowiedz-wstecz
check "sama podpowiedź niczego nie wysyła" "! sent 'odpowiedz=.OK'"
tap_outside; send clear; sleep 2

echo "== Rozmowy"
send call; sleep 3; shot dzwoni
tap 357 51
check "odebranie rozmowy" "wait_for 'sent kind=answered' 12"
send clear; sleep 2
check "po rozmowie wyspa się zwija" "wait_for is_collapsed 8"
send missed; sleep 3; shot nieodebrane
sleep 5
check "nieodebrane połączenie nie udaje rozmowy" "wait_for is_collapsed 6"
send clear; sleep 2

echo "== Aktywności na żywo"
send live; sleep 3; shot na-zywo
check "dostawa zajmuje wyspę" "is_grown"
tap_island; shot na-zywo-panel
tap_outside
send clear; sleep 2
check "po zakończeniu znika" "wait_for is_collapsed 8"
send download; sleep 3; shot pobieranie
check "pobieranie pokazuje postęp" "is_grown"
send clear; sleep 2

echo "== Nawigacja"
send navigation; sleep 3; shot nawigacja; sleep 5; shot nawigacja-zwinieta
send clear; sleep 2

echo "== Muzyka i dwie wyspy"
send music; sleep 4; shot muzyka
check "jedna aktywność to jedna wyspa" "! has_second_island"
send live; sleep 3; shot dwie-wyspy
check "druga aktywność dostaje kółko" "has_second_island"
echo "obszar dotyku: $(touch_region)"
tap 319 26; shot druga-otwarta
check "dotknięcie kółka otwiera panel" "is_wide"
tap_outside
send clear; sleep 2; send music; sleep 3
tap_island; shot muzyka-panel
tap 205 160
check "pauza z wyspy" "wait_for 'sent action=state:2' 12"
tap 250 112
check "przewijanie utworu z wyspy" "wait_for 'sent action=seek' 12"
tap 51 160
check "przycisk odtwarzacza (polubienie)" "wait_for 'sent action=custom:like' 12"
shot muzyka-po-przewinieciu
swipe 320 75 90 75; shot przesuniety-panel
check "przesunięcie w bok nie zamyka wyspy" "is_wide"
tap_outside
send clear; sleep 2

echo "== Nagranie animacji (6 razy wolniej)"
adb shell settings put global animator_duration_scale 6
send music; sleep 6
adb shell screenrecord --bit-rate 12000000 --time-limit 22 /sdcard/anim.mp4 &
RECORDER=$!
sleep 2; send live; sleep 6
adb shell input tap $((W / 2)) "$(px 24)"; sleep 6
adb shell input tap $((W / 2)) $((H * 3 / 4))
wait $RECORDER; sleep 2
adb shell settings put global animator_duration_scale 1
adb pull /sdcard/anim.mp4 "$OUT/anim.mp4" >/dev/null 2>&1
command -v ffmpeg >/dev/null || sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1
ffmpeg -loglevel error -y -i "$OUT/anim.mp4" -vf "crop=iw:470:0:0,fps=5,scale=400:-1,tile=5x22" -frames:v 1 "$OUT/anim.jpg" || true
send clear; sleep 2

echo "== Dźwięk, bateria"
set_volume() { adb shell cmd media_session volume --stream 3 --set "$1" >/dev/null; }
# Zrzut trwa dłużej niż sam komunikat, więc w tym czasie powtarzamy zdarzenie.
during() { (for value in $2; do eval "$1 $value"; sleep 0.8; done) & sleep 1.5; shot "$3"; wait; sleep 3; }
set_volume 4; sleep 4
echo "głośność przed: $(adb shell cmd media_session volume --stream 3 --get | tail -1)"
press_volume() { adb shell input keyevent "KEYCODE_VOLUME_$1"; }
# Bez muzyki pierwsze wciśnięcie tylko pokazuje suwak Androida, głośność zmienia dopiero drugie.
press_volume UP; sleep 1; press_volume UP
check "przycisk głośności pojawia się na wyspie" "wait_for is_grown 4"
echo "głośność po: $(adb shell cmd media_session volume --stream 3 --get | tail -1)"
adb logcat -d -s PixelIsland | grep "Głośność" | tail -5
sleep 2
during press_volume "UP UP DOWN UP UP DOWN" glosnosc
dnd() { adb shell cmd notification set_dnd "$1" >/dev/null; }
dnd on
check "Nie przeszkadzać pojawia się na wyspie" "wait_for is_grown 3"
sleep 3; during dnd "off on off on" nie-przeszkadzac
dnd off; sleep 3
ringer() { adb shell cmd audio set-ringer-mode "$1" >/dev/null 2>&1; }
during ringer "VIBRATE SILENT VIBRATE SILENT" wyciszenie
ringer NORMAL; sleep 3
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 50; sleep 4
adb shell dumpsys battery set level 18
check "słaba bateria pojawia się na wyspie" "wait_for is_grown 4"
shot slaba-bateria; sleep 4
adb shell dumpsys battery set level 82; sleep 2
adb shell dumpsys battery set ac 1; sleep 1; shot ladowanie; sleep 4
adb shell dumpsys battery reset; sleep 5

if [ "$TORCH" = 1 ]; then
  echo "== Latarka"
  open_quick; tap 52 81; shot latarka-kafelek
  tap_outside; shot latarka-zwinieta
  check "świecąca latarka zajmuje wyspę" "is_grown"
  tap_island; shot latarka-panel
  tap 54 75; tap_outside
  check "latarkę da się wyłączyć" "wait_for is_collapsed 8"
fi

echo "== Zrzut ekranu z wyspy"
shots_count() { adb shell ls /sdcard/Pictures/Screenshots 2>/dev/null | wc -l; }
BEFORE=$(shots_count)
open_quick; tap $TILE_SHOT 81
check "przycisk robi zrzut ekranu" "wait_for '[ \$(shots_count) -gt $BEFORE ]' 15"
sleep 6

echo "== Ekrany aplikacji"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4; shot aplikacja
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 5)) 600; sleep 2; shot aplikacja-nizej
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 8)) 600; sleep 2; shot aplikacja-dol
# Ulubione aplikacje: wiersz jest mniej więcej w połowie ekranu po przewinięciu na dół.
adb shell input tap $((W / 2)) $((H * 486 / 1000)); sleep 4
adb shell input tap $((W / 2)) $((H * 38 / 100)); sleep 1
adb shell input tap $((W / 2)) $((H * 45 / 100)); sleep 1
adb shell input tap $((W / 2)) $((H * 52 / 100)); sleep 1; shot ulubione
adb shell input keyevent KEYCODE_BACK; sleep 2
# Zamykamy przesunięciem w górę: dotknięcie obok trafiłoby w przełącznik pod spodem.
open_quick; shot szybki-panel-ulubione; swipe 200 60 200 15
TAB_Y=$((H - $(px 60)))
for tab in 3-powiadomienia 5-wyglad 7-czas; do
  adb shell input tap $((W * ${tab%%-*} / 8)) $TAB_Y; sleep 3; shot "${tab#*-}"
done

echo "== Orientacja pozioma"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 4
check "w poziomie wyspy nie ma" "! island_exists"
adb logcat -d -s PixelIsland | tail -3
adb shell settings put system user_rotation 0; sleep 4
check "po powrocie wyspa wraca" "island_exists"

echo "== Minutnik przy zgaszonym ekranie"
adb shell input keyevent KEYCODE_HOME; sleep 2
open_quick; tap $TILE_TIMER 81; shot minutnik-wybor
tap 70 161; shot minutnik
tap_outside; shot minutnik-zwiniety
tap_island
tap 163 51; tap 163 51; shot minutnik-plus
tap 107 51; tap_outside
check "minutnik da się zatrzymać" "wait_for is_collapsed 8"
open_quick; tap $TILE_TIMER 81; tap 70 161; tap_outside
tap_island; tap_outside
adb shell input keyevent KEYCODE_SLEEP
check "alarm dzwoni przy zgaszonym ekranie" "wait_for 'adb shell dumpsys notification | grep -q \"NotificationRecord.*$PKG.*id=9002\"' 80"
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 4; shot koniec-czasu
tap_island
check "dotknięcie wyspy wyłącza alarm" "! adb shell dumpsys notification | grep -q 'NotificationRecord.*$PKG.*id=9002'"

echo "== Blokada telefonu z wyspy"
sleep 3; open_quick; tap $TILE_LOCK 81
check "przycisk blokuje telefon" "wait_for is_asleep 10"
adb shell input keyevent KEYCODE_WAKEUP; sleep 2; adb shell wm dismiss-keyguard; shot odblokowanie
sleep 4; shot po-odblokowaniu

echo "== Treść powiadomień a blokada (z PIN-em)"
adb shell input keyevent KEYCODE_HOME; adb shell locksettings set-pin 1234; sleep 2
adb shell settings put secure lock_screen_lock_after_timeout 0
lock_state() { adb logcat -d -s PixelIsland | grep "Blokada:" | tail -1; }
is_secured() { lock_state | grep -q "chroniona=true"; }
is_open() { lock_state | grep -q "ekran blokady=false"; }
last_visibility() { adb logcat -d -s PixelIsland | grep "Powiadomienie: na blokadzie" | tail -1; }
phone_hides() { adb shell settings put secure lock_screen_allow_private_notifications "$1"; sleep 2; }
send clear; adb shell input keyevent KEYCODE_SLEEP; sleep 8; adb shell input keyevent KEYCODE_WAKEUP
check "wyspa widzi, że telefon jest zablokowany" "wait_for is_secured 6"
phone_hides 1; send message; sleep 3; shot blokada-jawna
check "telefon pozwala, więc treść jest widoczna na blokadzie" "last_visibility | grep -q jawne"
send clear; sleep 2; adb shell input keyevent KEYCODE_WAKEUP
phone_hides 0; send message; sleep 3; shot blokada-ukryta
check "telefon ukrywa, więc wyspa też ukrywa" "last_visibility | grep -q ukryte"
send clear; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 3
adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER
check "po odblokowaniu pojawia się kłódka" "wait_for is_grown 5"
shot klodka
check "po wpisaniu PIN-u wyspa wie, że telefon jest odblokowany" "wait_for is_open 6"
sleep 4; send message; sleep 2; shot po-pinie-tresc
# Kilka szybkich blokad i odblokowań: stan nie może się zaciąć.
for _ in 1 2 3; do
  adb shell input keyevent KEYCODE_SLEEP; sleep 1; adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard; sleep 2; adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 2
done
# Wolny emulator czasem gubi PIN i telefon naprawdę zostaje zablokowany. O tym, czy jest zablokowany, mówi
# system, a nie wyspa, więc zacięty stan wyspy nadal nie przejdzie.
phone_locked() { adb shell dumpsys trust | grep -m1 "(current)" | grep -q "deviceLocked=1"; }
adb shell dumpsys trust | grep -m1 "(current)"
for attempt in 1 2 3; do
  phone_locked || break
  echo "-- próba $attempt: telefon nadal zablokowany, wpisuję PIN jeszcze raz"
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 4
  adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 4
done
check "telefon jest odblokowany" "! phone_locked"
check "stan blokady nie zacina się" "wait_for is_open 6"
adb logcat -d -s PixelIsland | grep -E "Blokada:|ekranu blokady" | tail -14
phone_hides 1; adb shell locksettings clear --old 1234; send clear; sleep 2

echo "== Bez systemowych dymków"
# Dotyka elementu o podanym napisie (wyrażenie regularne).
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local bounds
  bounds=$(adb shell cat /sdcard/ui.xml | grep -oE "(text|content-desc)=\"($1)\"[^>]*bounds=\"[^\"]+\"" | head -1 | grep -oE "[0-9]+" | tail -4 | tr '\n' ' ')
  [ -z "$bounds" ] && { echo "-- nie widać: $1"; return 1; }
  set -- $bounds
  adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 3
}
channel_importance() { adb shell dumpsys notification | grep -A400 "AppSettings: $TEST " | grep -m1 -oE "mId='tests'.*mImportance=[0-9]" | grep -oE "[0-9]$"; }
# Czy Android rysuje teraz własny dymek.
headsup() { adb shell dumpsys window windows | grep -A30 "NotificationShade}" | grep -m1 -oE "touchable region=SkRegion.*"; }
adb shell input keyevent KEYCODE_HOME; sleep 1; send message; sleep 2; shot dymek-przed; echo "okno dymku przed: $(headsup)"; send clear
echo "ważność przed: $(channel_importance)"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
adb shell input tap $((W * 3 / 8)) $((H - $(px 60))); sleep 3
tap_text "Ukryj systemowe dymki"; shot dymki-wyjasnienie
tap_text "Dalej"; shot dymki-zgoda-bluetooth
tap_text "Allow|ALLOW"; shot dymki-urzadzenia
adb shell input keyevent KEYCODE_BACK; sleep 1
# Emulator nie ma sparowanych urządzeń, więc połączenie dodajemy z powłoki. Samo pytanie systemu trzeba sprawdzić na telefonie.
adb shell cmd companiondevice associate 0 $PKG 00:11:22:33:44:55; sleep 2
tap_text "Ukryj systemowe dymki"; shot dymki-wlaczone
adb shell input keyevent KEYCODE_HOME; sleep 1
send message; sleep 9; send clear; sleep 3
echo "ważność po: $(channel_importance)"
adb logcat -d -s PixelIsland | grep -iE "dymk" | tail -6
check "dymek jest wyłączony, a dźwięk zostaje" "[ \"\$(channel_importance)\" = 3 ]"
send message; sleep 2; shot dymek-po; echo "okno dymku po: $(headsup)"
check "wyspa nadal pokazuje powiadomienie" "is_wide"
sleep 6; shot kropka; send clear; sleep 2
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
tap_text "Ukryj systemowe dymki"; sleep 2; shot historia
echo "ważność po wyłączeniu: $(channel_importance)"
check "wyłączenie opcji przywraca dymki" "[ \"\$(channel_importance)\" = 4 ]"

echo "== Kilka minutników"
adb shell input keyevent KEYCODE_HOME; sleep 2
open_quick; tap $TILE_TIMER 81; tap 250 161; tap_outside
open_quick; tap $TILE_TIMER 81; tap 160 161; shot dwa-minutniki; tap_outside
open_clock() { adb shell am start -W -n $PKG/.MainActivity --es tab CLOCK >/dev/null; sleep 4; }
timers_count() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -oE 'text="Anuluj"' | wc -l; }
open_clock; shot czas-dwa-minutniki
check "dwa minutniki działają obok siebie" "[ \$(timers_count) = 2 ]"
tap_text "Anuluj"; tap_text "Anuluj"
check "oba da się usunąć" "[ \$(timers_count) = 0 ]"

echo "== Kalendarz"
CAL="content://com.android.calendar"
adb shell "content insert --uri '$CAL/calendars?caller_is_syncadapter=true&account_name=test&account_type=LOCAL' --bind account_name:s:test --bind account_type:s:LOCAL --bind name:s:test --bind calendar_displayName:s:test --bind calendar_access_level:i:700 --bind ownerAccount:s:test --bind visible:i:1 --bind sync_events:i:1 --bind calendar_color:i:255"
CAL_ID=$(adb shell "content query --uri $CAL/calendars --projection _id --where \"account_name='test'\"" | grep -oE "_id=[0-9]+" | head -1 | cut -d= -f2)
START=$((($(adb shell date +%s | tr -d '\r') + 600) * 1000))
adb shell "content insert --uri $CAL/events --bind calendar_id:i:$CAL_ID --bind title:s:Dentysta --bind eventLocation:s:Rynek --bind dtstart:l:$START --bind dtend:l:$((START + 1800000)) --bind eventTimezone:s:UTC"
echo "kalendarz $CAL_ID: $(adb shell "content query --uri $CAL/events --projection title:dtstart" | tail -1)"
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600; sleep 2
tap_text "Najbliższe wydarzenie"; shot kalendarz-zgoda
tap_text "Allow|ALLOW"; shot kalendarz-wlaczony
adb shell input keyevent KEYCODE_HOME; sleep 3; shot kalendarz-odliczanie
check "wyspa odlicza do wydarzenia" "wait_for is_grown 10"
tap_island; shot kalendarz-panel; tap_outside
open_quick; shot kalendarz-szybki-panel; tap_outside
adb shell "content delete --uri $CAL/events --where \"title='Dentysta'\""
check "usunięte wydarzenie znika z wyspy" "wait_for is_collapsed 15"

echo "== Muzyka do snu"
# Zamiast czekać 15 minut przestawiamy zegar o 14 i ubijamy proces: po starcie zostaje mu minuta.
media_volume() { adb shell cmd media_session volume --stream 3 --get | grep -oE "volume is [0-9]+" | grep -oE "[0-9]+"; }
adb shell input keyevent KEYCODE_HOME; set_volume 10; sleep 4
send music; sleep 4; tap_island; tap 359 67; shot sen-wybor
tap 86 220; shot sen-ustawiony; tap_outside
VOLUME_BEFORE=$(media_volume)
# Zegar o podaną liczbę minut do przodu.
skip_minutes() { adb shell "date @$(($(adb shell date +%s | tr -d '\r') + $1 * 60))" >/dev/null; }
if adb root >/dev/null 2>&1; then
  sleep 4; adb wait-for-device
  adb shell settings put global auto_time 0
  # Czyścimy log, żeby nie pomylić tej pauzy z wcześniejszą, ale awarie sprzed czyszczenia zostają w pliku.
  adb logcat -d > "$OUT/logcat-wczesniej.txt"; adb logcat -c
  skip_minutes 14
  adb shell "kill -9 \$(pidof $PKG)"
  check "po ubiciu procesu wyspa wraca" "wait_for island_exists 40"
  for _ in $(seq 1 30); do sleep 3; echo -n "$(media_volume) "; sent "action=state:2" && break; done; echo
  check "muzyka zatrzymuje się sama" "sent action=state:2"
  adb logcat -d -s PixelIsland | grep "do snu"
  check "przed zatrzymaniem robi się cicho" "logged 'do snu: zatrzymuję przy głośności 0'"
  check "głośność wraca" "wait_for '[ \"\$(media_volume)\" = $VOLUME_BEFORE ]' 8"
  echo "== Odłożone powiadomienie wraca po 15 minutach"
  # Powłoka nie może sama przywrócić powiadomienia, więc tu też przestawiamy zegar.
  send clear; sleep 3; send message; sleep 2
  tap 359 136; tap 103 136
  check "odłożone znika" "wait_for '[ -z \"\$(active_key 1)\" ]' 8"
  sleep 4
  check "wyspa jest zwinięta" "wait_for is_collapsed 8"
  skip_minutes 16
  check "po czasie wraca na wyspę" "wait_for is_wide 40"
  shot odlozone-wrocilo
  echo "== Przypomnienie z wyspy"
  send clear; sleep 8
  open_quick; tap $TILE_TIMER 81; shot przypomnienie-przycisk
  tap 205 213
  check "pisanie przypomnienia otwiera klawiaturę" "wait_for keyboard_shown 15"
  adb shell input text Kawa; sleep 2; shot przypomnienie-pisanie
  tap 65 126; shot przypomnienie-zapisane
  reminder_planned() { adb shell dumpsys alarm | grep -q "walarm\*:REMINDER"; }
  check "przypomnienie jest zaplanowane" "wait_for reminder_planned 5"
  sleep 3; skip_minutes 11
  check "o wybranej porze przychodzi na wyspę" "wait_for is_wide 40"
  shot przypomnienie-przyszlo
  check "przypomnienie jest na liście telefonu" "adb shell cmd notification list | grep -q '$PKG|.*|reminder|'"
else
  echo "-- bez roota nie da się przestawić zegara, pomijam"
fi
send clear; sleep 2

echo "== Awarie"
touch "$OUT/logcat-wczesniej.txt"
{ cat "$OUT/logcat-wczesniej.txt"; adb logcat -d; } > "$OUT/logcat.txt"
grep -A14 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -A14 "Process: $PKG" | head -40
check "brak awarii aplikacji" "! grep -A3 'FATAL EXCEPTION' '$OUT/logcat.txt' | grep -q 'Process: $PKG'"

# Zmniejszone zrzuty w logu, żeby dało się je obejrzeć bez pobierania artefaktu.
python3 -m pip install --quiet pillow >/dev/null 2>&1 || true
python3 - "$OUT" <<'PY'
import base64, io, pathlib, sys
from PIL import Image
folder = pathlib.Path(sys.argv[1])
for path in sorted(folder.glob("*.png")) + sorted(folder.glob("anim.jpg")):
    image = Image.open(path).convert("RGB")
    if path.suffix == ".png":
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
