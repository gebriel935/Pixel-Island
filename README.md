# Pixel Island 0.1.0 (Beta) (Google Pixel 9a • Android 17)

Natywna aplikacja Android napisana w **Kotlinie** oraz **Jetpack Compose**, tworząca interaktywną nakładkę systemową **Dynamic Island** wokół wycięcia przedniego aparatu na smartfonie **Google Pixel 9a** (z pełnym wsparciem dla Androida 17).

## Główne funkcje

1. **Prawdziwa nakładka na pasku statusu przy kamerze (`WindowManager` + `TYPE_ACCESSIBILITY_OVERLAY`)**:
   - Działa jako usługa pierwszego planu (`ForegroundService` typu `specialUse`) współpracująca z `IslandAccessibilityService` (`TYPE_ACCESSIBILITY_OVERLAY`), dzięki czemu wyspa jest w 100% klikalna bezpośrednio na pasku statusu wokół otworu przedniej kamery bez przesuwania jej w dół.
   - Obsługuje rysowanie w obszarze wycięcia ekranu (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, `fitInsetsTypes = 0`) z nienaruszalną strefą martwą na fizyczny obiektyw kamery Pixel 9a.
2. **Obsługa połączeń przychodzących i trwających rozmów**:
   - Wykrywanie połączeń przychodzących oraz trwających rozmów z aplikacji Telefon Google (`com.google.android.dialer`) oraz komunikatorów VoIP (`Notification.CATEGORY_CALL` / `Notification.CallStyle` + wsparcie `TelephonyCallback`).
   - Przyciski **Odbierz** oraz **Odrzuć / Rozłącz** bezpośrednio na wyspie oraz żywy licznik czasu trwania rozmowy (`MM:SS`).
3. **Osobny Stoper (Start / Pauza / Międzyczas / Reset) oraz Minutnik (Timer)**:
   - Precyzyjny stoper oparty o `SystemClock.elapsedRealtime()` z pomiarem do setnych części sekundy (`MM:SS.cc`), rejestracją międzyczasów (okrążeń) i sterowaniem z wyspy.
   - Niezależny minutnik (Timer) z presetami, szybkim dodawaniem `+1 min` oraz wizualnym alarmem.
4. **Integracja z nawigacją Google Maps (Turn-by-Turn)**:
   - Przechwytywanie aktywnych wskazówek nawigacyjnych z Google Maps (`com.google.android.apps.maps`, `Notification.CATEGORY_NAVIGATION`).
   - Wyświetlanie ikony manewru (strzałki zakrętu z `LargeIcon`), dystansu do manewru, nazwy ulicy oraz czasu przyjazdu (ETA) zarówno na zwiniętej, jak i rozwiniętej wyspie.
5. **Integracja ze Spotify i MediaSession**:
   - Automatyczne wykrywanie sesji Spotify (`com.spotify.music`) oraz innych odtwarzaczy.
   - Wyświetlanie okładki albumu, animowanego przejścia tytułu utworu, płynnego czasu trwania (`MM:SS / MM:SS`), interaktywnego paska postępu z przewijaniem (`seekTo`) oraz obsługa gestów przesunięcia (swipe w lewo/prawo zmienia utwór).
6. **Obsługa słuchawek Bluetooth, baterii i powiadomień**:
   - Wykrywanie słuchawek Bluetooth wraz z odczytem poziomu baterii.
   - Podgląd przychodzących powiadomień (z obsługą gestu swipe do odrzucenia) oraz historia ostatnich 6 powiadomień.
   - Animacja podłączenia ładowarki i diagnostyka temperatury ogniwa.
