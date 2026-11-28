# Pixel Island (Google Pixel 9a • Android 17)

Natywna aplikacja Android napisana w **Kotlinie** oraz **Jetpack Compose**, tworząca interaktywną nakładkę systemową **Dynamic Island** wokół wycięcia przedniego aparatu na smartfonie **Google Pixel 9a** (z pełnym wsparciem dla Androida 17).

## Główne funkcje

1. **Prawdziwa nakładka systemowa (`WindowManager`)**:
   - Działa jako usługa pierwszego planu (`ForegroundService` typu `specialUse`) z oknem `TYPE_APPLICATION_OVERLAY`.
   - Obsługuje rysowanie w obszarze wycięcia ekranu (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`) ze strefą martwą na fizyczny obiektyw kamery Pixel 9a.
2. **Fizyka animacji rozszerzania i zwijania**:
   - Płynne animacje sprężynowe (`spring`) z możliwością konfiguracji sprężystości w ustawieniach.
   - Obsługa wielu trybów widoku: Czuwanie, Muzyka (Spotify / MediaSession), Timer, Ładowanie baterii, Słuchawki Bluetooth, Powiadomienia przychodzące oraz Pełny widok rozwinięty.
3. **Integracja ze Spotify i MediaSession**:
   - Automatyczne wykrywanie sesji Spotify (`com.spotify.music`) oraz innych odtwarzaczy (YouTube Music, Tidal, Apple Music).
   - Wyświetlanie okładki albumu (`Bitmap` z `MediaMetadata`), tytułu, wykonawcy, paska postępu utworu oraz animowanego korektora graficznego (equalizera).
   - Pełne sterowanie odtwarzaniem (Poprzedni, Play/Pauza, Następny) oraz szybkie otwieranie aplikacji Spotify po dotknięciu okładki.
4. **Obsługa słuchawek Bluetooth**:
   - Wykrywanie podłączenia i rozłączenia słuchawek Bluetooth (`ACTION_ACL_CONNECTED`, `ACTION_ACL_DISCONNECTED`, `ACTION_CONNECTION_STATE_CHANGED`) oraz odczyt poziomu baterii słuchawek (`ACTION_BATTERY_LEVEL_CHANGED`).
   - Dedykowana animacja wyskakującego powiadomienia na wyspie z nazwą urządzenia i poziomem naładowania.
5. **Powiadomienia systemowe na wyspie**:
   - Przechwytywanie przychodzących powiadomień z komunikatorów i aplikacji przez `NotificationListenerService`.
   - Prezentacja nadawcy, treści wiadomości i nazwy aplikacji na wyspie z opcją otwarcia (`PendingIntent`) lub odrzucenia.
6. **Ładowanie i diagnostyka baterii**:
   - Monitorowanie poziomu naładowania, statusu zasilania (AC / USB / Indukcyjne) oraz temperatury ogniwa.
   - Automatyczna animacja na wyspie w momencie podłączenia ładowarki.
7. **Wbudowany Timer**:
   - Szybkie presety (1, 3, 5, 10, 15, 30 min), możliwość dodania `+1 min` bezpośrednio z wyspy, wstrzymywanie, wznawianie oraz wizualny alarm po zakończeniu odliczania.
8. **Panel ustawień i personalizacji Premium**:
   - Kalibracja wymiarów i pozycji X/Y co do 1 dp pod wycięcie aparatu w Pixelu 9a.
   - Gotowe presety wymiarów, wybór kolorów akcentu (w tym Spotify Green i Pixel Bay Blue), przełączniki modułów oraz Centrum Testowe do natychmiastowej symulacji zdarzeń.

## Kompilacja przez GitHub Actions

Projekt zawiera gotowy workflow w pliku `.github/workflows/android.yml`. Po przesłaniu plików do repozytorium GitHub automatycznie buduje instalacyjny plik `app-debug.apk` i udostępnia go w sekcji **Actions -> Artifacts -> Pixel-Island-APK**.

> **Uwaga techniczna dot. SDK:** Aby zagwarantować deterministyczną kompilację na standardowych maszynach `ubuntu-latest` w GitHub Actions bez błędów brakujących pakietów preview, `compileSdk` i `targetSdk` są ustawione na stabilne API 35, przy jednoczesnym zachowaniu pełnej kompatybilności z uprawnieniami, usługami `specialUse` oraz odbiornikami `RECEIVER_EXPORTED` wymaganymi przez system **Android 17** na Google Pixel 9a.
