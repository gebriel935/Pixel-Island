# Pixel Island

Interaktywna wyspa przy przednim aparacie: muzyka, powiadomienia, rozmowy, nawigacja, ładowanie, słuchawki
i minutnik. Prawdziwa nakładka systemowa na Androida, bez roota. Kotlin i Jetpack Compose.

Telefon docelowy: Google Pixel 9a. Minimalny system: Android 10.

**[Pobierz najnowszy APK](https://github.com/gebriel935/Pixel-Island/releases)**

## Obsługa

| Gest | Działanie |
| --- | --- |
| Dotknięcie | otwiera panel, a na powiadomieniu otwiera rozmowę |
| Dotknięcie obok albo przesunięcie w górę | zamyka panel |
| Przesunięcie w bok | odrzuca powiadomienie, a przy muzyce zmienia utwór |
| Przytrzymanie | ustawienia |

## Pierwsze uruchomienie

1. **Wyspa przy aparacie**: włącz Pixel Island w ustawieniach ułatwień dostępu. Android pozwala rysować nad paskiem
   stanu tylko takim usługom. Usługa nie odbiera zdarzeń i nie czyta ekranu
   ([konfiguracja](app/src/main/res/xml/accessibility_service_config.xml)).
2. **Powiadomienia i muzyka**: daj dostęp do powiadomień.

Jeśli przełącznik jest wyszarzony, otwórz informacje o aplikacji → menu ⋮ → „Zezwól na ustawienia z ograniczeniami”.

Z włączoną Zaawansowaną ochroną Android blokuje usługi ułatwień dostępu spoza sklepu. Zostaje tryb zapasowy:
zwykła nakładka tuż pod paskiem stanu, ze stałym powiadomieniem.

## Prywatność

Aplikacja nie ma dostępu do internetu. Historia powiadomień (50 ostatnich) zostaje w telefonie, nie trafia do kopii
zapasowej i można ją wyłączyć.

## Budowanie

Każdy push buduje APK w zakładce Actions (workflow *Build Pixel Island APK*). Lokalnie:

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Podpisane wydanie wymaga sekretów `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`
i `SIGNING_KEY_PASSWORD`. Nowe wydanie: podnieś `versionCode` i `versionName`, dodaj `release-notes/X.Y.Z.md`
i wypchnij tag `vX.Y.Z`.

Workflow *Test on emulator* instaluje APK na emulatorze i sprawdza okno wyspy, otwieranie powiadomień, alarm
minutnika i orientację poziomą.

## Struktura

```
app/src/main/java/com/pixelisland/app/
├── IslandAccessibilityService   gospodarz wyspy (nad paskiem stanu)
├── IslandOverlayService         tryb zapasowy
├── MediaNotificationListener    powiadomienia, rozmowy, nawigacja, odtwarzacze
├── model/    stan wyspy i zasada, co jest teraz najważniejsze
├── logic/    czysta logika z testami: filtr powiadomień, położenie, czas, kolor okładki
├── data/     repozytorium stanu i zapis ustawień
├── system/   okno wyspy, zdarzenia telefonu, alarm, odtwarzacze
├── island/   wygląd i animacja wyspy
└── ui/       ekran ustawień
```

Nowa funkcja to zwykle: pole w `IslandState`, wpis w `IslandState.mode()` albo `compactContent()` i widok w `island/`.

## Znane ograniczenia

- Odpowiadanie na wiadomość z poziomu wyspy nie jest jeszcze możliwe.
- Bateria słuchawek pojawia się tylko, gdy słuchawki i system ją udostępniają.
- Sprawdzone urządzenia: zob. [DEVICE_TESTING.md](DEVICE_TESTING.md).
