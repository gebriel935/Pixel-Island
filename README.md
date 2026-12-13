# Pixel Island

Fundament aplikacji na Androida, która rysuje animowaną wyspę w stylu Dynamic Island wokół
przedniego aparatu – nad paskiem stanu i nad innymi aplikacjami. Bez roota.

Cel: Google Pixel 9a, Android 17 · Kotlin + Jetpack Compose · wersja 0.1.0 (fundament)

## Co działa w tej wersji

- Okno wyspy rysowane przez usługę dostępności (`TYPE_ACCESSIBILITY_OVERLAY`), widoczne nad
  paskiem stanu i innymi aplikacjami; ustawiane na środku wycięcia aparatu (`Display.cutout`).
- Animacja rozwijania i zwijania (sprężyna): rozmiar, promień rogów i treść zmieniają się płynnie.
- Dotknięcie wyspy rozwija i zwija ją; dotknięcie poza nią zwija.
- Okno ma zawsze minimalny rozmiar – zwinięta wyspa nie przechwytuje dotyku nad treścią aplikacji.
- W orientacji poziomej wyspa jest ukrywana (aparat jest wtedy z boku).
- Ekran ustawień: stan usługi, przełącznik „Pokaż wyspę", test animacji,
  suwaki szerokości, wysokości i pozycji w pionie (zapis w DataStore), przywracanie domyślnych.
- Okno z objaśnieniem, zanim użytkownik trafi do ustawień dostępności.
- Architektura gotowa na kolejne moduły (zob. „Jak dodać funkcję").

Nie ma jeszcze: powiadomień, odtwarzacza muzyki, historii, rozwijanego panelu, efektów.

## Dlaczego usługa dostępności, a nie „Wyświetlanie nad innymi aplikacjami"

Zwykła nakładka (`SYSTEM_ALERT_WINDOW` / `TYPE_APPLICATION_OVERLAY`) jest według dokumentacji Androida
rysowana poniżej krytycznych okien systemowych, takich jak pasek stanu. Aparat leży w obszarze paska
stanu, więc taka wyspa byłaby pod nim, a dotyk w tym obszarze przejmowałby pasek. Nad paskiem
może rysować tylko okno typu `TYPE_ACCESSIBILITY_OVERLAY`, dostępne dla usług dostępności.

Usługa Pixel Island nie subskrybuje zdarzeń i nie czyta treści ekranu
(`app/src/main/res/xml/accessibility_service_config.xml`).

## Pierwsze uruchomienie na telefonie

1. Zainstaluj APK i otwórz Pixel Island.
2. Dotknij „Włącz usługę dostępności" i przejdź do ustawień dostępności.
3. Wybierz Pixel Island i włącz przełącznik.
4. Jeśli przełącznik jest zablokowany (dotyczy aplikacji spoza sklepu, Android 13+): Ustawienia →
   Aplikacje → Pixel Island → menu ⋮ → „Zezwól na ustawienia z ograniczeniami", potem punkt 3.
5. Wróć do aplikacji. Jeśli wyspa nie pokrywa się z aparatem, popraw suwaki w „Wygląd i położenie".

Uwaga: w Androidzie 17 włączona Zaawansowana ochrona (Advanced Protection) blokuje usługi dostępności
z aplikacji, które nie są narzędziami dla osób z niepełnosprawnościami. Przy włączonej ochronie
wyspa nie zadziała.

## Budowanie APK przez GitHub Actions

1. Utwórz repozytorium na GitHubie i wgraj całą zawartość projektu, także ukryty katalog `.github`.
2. Wejdź w Actions → „Build APK" → Run workflow (uruchamia się też po każdym pushu).
3. Po zakończeniu pobierz artefakt `PixelIsland-debug-apk` (ZIP z plikiem `app-debug.apk`).

Plik `gradle/wrapper/gradle-wrapper.jar` jest binarny; jeśli go brakuje, workflow generuje go sam.
Lokalnie: otwórz projekt w Android Studio (JDK 17+) albo wykonaj raz `gradle wrapper --gradle-version 8.14.8`,
a potem `./gradlew assembleDebug`. APK trafia do `app/build/outputs/apk/debug/`.

Wersje: AGP 8.13.2 · Gradle 8.14.8 · Kotlin 2.2.21 · Compose BOM 2025.12.00 · compileSdk/targetSdk 36 · minSdk 31.
Wszystkie w `gradle/libs.versions.toml` i `gradle/wrapper/gradle-wrapper.properties`.

## Struktura

```
app/src/main/java/com/pixelisland/app/
├── PixelIslandApp.kt            Application, trzyma AppContainer
├── MainActivity.kt              ekran ustawień
├── core/                        AppContainer (ręczne DI), ustawienia (DataStore)
├── island/                      logika i wygląd wyspy – bez zależności od okien Androida
│   ├── IslandContent.kt         punkt rozszerzeń: kontrakt treści wyspy
│   ├── IslandController.kt      stan (rozwinięta?) i rejestr treści
│   ├── IslandGeometry.kt        wymiary zwiniętej i rozwiniętej wyspy
│   ├── content/StatusContent.kt wbudowana treść „Wyspa działa"
│   └── ui/IslandHost.kt         animowany kształt wyspy (Compose)
├── overlay/                     integracja z systemem
│   ├── IslandAccessibilityService.kt  gospodarz okna, spina ustawienia i stan
│   ├── IslandOverlay.kt         ComposeView w WindowManager, rozmiary i pozycja okna
│   ├── OverlayLifecycleOwner.kt cykl życia dla Compose poza Activity
│   └── ScreenMetrics.kt         środek wycięcia aparatu, wysokość paska stanu
└── ui/                          MainViewModel, motyw, SettingsScreen
```

## Jak dodać funkcję (np. powiadomienia, muzykę)

1. Zaimplementuj `IslandContent`: `id`, `priority`, `expandedContentHeight`, `Compact()`, `Expanded()`.
2. Z własnego modułu wywołaj `container.islandController.publish(content)`,
   a gdy treść przestaje być potrzebna – `remove(id)`. Wyspa pokazuje treść o najwyższym priorytecie.
3. Rozwiń wyspę przez `islandController.expand()`.

Zależności do dodania później:

- Powiadomienia: `NotificationListenerService` + osobna zgoda „Dostęp do powiadomień".
  Dla aplikacji spoza sklepu trzeba najpierw dać „Zezwól na ustawienia z ograniczeniami".
- Muzyka: `MediaSessionManager.getActiveSessions(...)` – wymaga tego samego dostępu do powiadomień.
- Wydanie: dodaj podpisywanie (keystore w sekretach GitHuba) i włącz minifikację w `app/build.gradle.kts`.

## Znane ograniczenia

- Okno jest przezroczyste, ale w trybie rozwiniętym obejmuje wyspę z 16 dp zapasu; dotknięcie w tym
  zapasie zwija wyspę i nie trafia do aplikacji pod spodem.
- Wymiary domyślne (100 × 32 dp) to punkt wyjścia – dopasuj je suwakami do swojego aparatu.
