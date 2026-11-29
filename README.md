# Pixel Island (Google Pixel 9a • Android 17)

Natywna aplikacja Android napisana w **Kotlinie** oraz **Jetpack Compose**, tworząca interaktywną nakładkę systemową **Dynamic Island** wokół wycięcia przedniego aparatu na smartfonie **Google Pixel 9a** (z pełnym wsparciem dla Androida 17).

## Główne funkcje (Wersja 2.1 - Po audycie i optymalizacji)

1. **Prawdziwa nakładka systemowa (`WindowManager`)**:
   - Działa jako usługa pierwszego planu (`ForegroundService` typu `specialUse`) z oknem `TYPE_APPLICATION_OVERLAY`.
   - Obsługuje rysowanie w obszarze wycięcia ekranu (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`) ze strefą martwą na fizyczny obiektyw kamery Pixel 9a.
   - Automatycznie zwija rozwiniętą wyspę po dotknięciu ekranu poza jej obszarem (`FLAG_WATCH_OUTSIDE_TOUCH`) oraz automatycznie wznawia działanie po restarcie systemu (`START_STICKY` + `BootCompletedReceiver`).
2. **Fizyka animacji rozszerzania i zwijania**:
   - Płynne animacje sprężynowe (`spring`) z możliwością konfiguracji sprężystości w ustawieniach.
   - Zoptymalizowane aktualizacje `WindowManager` (`distinctUntilChanged` wyłącznie przy zmianie pozycji X/Y lub flag okna) eliminujące spadki klatek podczas animacji.
3. **Integracja ze Spotify i MediaSession**:
   - Automatyczne wykrywanie sesji Spotify (`com.spotify.music`) oraz innych odtwarzaczy (YouTube Music, Tidal, Apple Music).
   - Płynne odświeżanie paska postępu utworu w czasie rzeczywistym w oparciu o `SystemClock.elapsedRealtime()` oraz prędkość odtwarzania (`playbackSpeed`), aktywne wyłącznie podczas odtwarzania (`STATE_PLAYING`).
   - Pamięć podręczna (cache) przeskalowanych okładek albumów zapobiegająca zbędnym alokacjom `Bitmap`.
4. **Obsługa słuchawek Bluetooth i BLE Audio**:
   - Połączenie natywnego `AudioManager.AudioDeviceCallback` (wykrywającego słuchawki A2DP, SCO oraz nowoczesne BLE Audio / Pixel Buds Pro 2 od razu przy starcie usługi) z odbiornikiem `BroadcastReceiver`.
   - Bezpieczny odczyt poziomu baterii słuchawek zgodny z restrykcjami Androida 17 (`BLUETOOTH_CONNECT`).
5. **Powiadomienia systemowe na wyspie**:
   - Przechwytywanie przychodzących powiadomień przez `NotificationListenerService` oraz automatyczne ukrywanie ich po odrzuceniu w systemie (`onNotificationRemoved`).
   - Pełna obsługa otwierania powiadomień (`PendingIntent`) zgodna z wymogami Background Activity Launch (BAL) na Androidzie 14–17 (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED`).
6. **Ładowanie i diagnostyka baterii**:
   - Natychmiastowy odczyt rzeczywistego poziomu naładowania przy starcie aplikacji i usługi (eliminacja fałszywych wartości początkowych i fałszywych wyzwoleń animacji ładowania).
7. **Precyzyjny Timer oparty na zegarze monotonicznym**:
   - Odliczanie oparte o `SystemClock.elapsedRealtime()` odporne na dryf czasowy oraz uśpienie procesora.
8. **Panel ustawień i personalizacji Premium**:
   - Kalibracja wymiarów i pozycji X/Y co do 1 dp pod wycięcie aparatu w Pixelu 9a.

## Kompilacja przez GitHub Actions

Projekt zawiera gotowy workflow w pliku `.github/workflows/android.yml`. Po przesłaniu plików do repozytorium GitHub automatycznie buduje instalacyjny plik `app-debug.apk` i udostępnia go w sekcji **Actions -> Artifacts -> Pixel-Island-APK**.
