# Pixel Island

Interaktywna wyspa przy przednim aparacie: muzyka, powiadomienia z odpowiadaniem, rozmowy, nawigacja, aktywności
na żywo, latarka, dźwięk, ładowanie, słuchawki i minutnik. Prawdziwa nakładka systemowa na Androida, bez roota. Kotlin i Jetpack Compose.

Telefon docelowy: Google Pixel 9a. Minimalny system: Android 10.

**[Pobierz najnowszy APK](https://github.com/gebriel935/Pixel-Island/releases)**

## Obsługa

| Gest | Działanie |
| --- | --- |
| Dotknięcie | otwiera panel, a na powiadomieniu otwiera rozmowę |
| Dotknięcie obok albo przesunięcie w górę | zamyka panel |
| Przesunięcie w bok | odrzuca powiadomienie, przy zwiniętej wyspie zmienia utwór, a w panelu przechodzi do kolejnej rzeczy |
| Przesunięcie w bok na powiadomieniu w panelu | pokazuje starsze i nowsze nieotwarte powiadomienia (do 10) |
| Zegar na powiadomieniu | odkłada je na 15 minut albo godzinę |
| Księżyc w panelu muzyki | ścisza i zatrzymuje muzykę po 15, 30 lub 60 minutach |
| Dotknięcie kółka obok | otwiera drugą aktywność |
| Przytrzymanie | ustawienia, a na powiadomieniu cała treść |

W ustawieniach można włączyć „Przytrzymaj, aby rozwinąć”: wtedy dotknięcie otwiera aplikację, jak w iPhonie.

## Czas

- **Minutniki:** do pięciu naraz, każdy może mieć nazwę. Na wyspie widać ten, który skończy się pierwszy.
- **Przypomnienia:** kafelek minutnika → „Napisz przypomnienie”, treść i pora. O tej porze przychodzi zwykłe powiadomienie.
- **Kalendarz:** po włączeniu w zakładce Czas wyspa odlicza na 15 minut przed wydarzeniem. Wymaga zgody na kalendarz;
  aplikacja tylko go czyta.

## Pierwsze uruchomienie

1. **Wyspa przy aparacie**: włącz Pixel Island w ustawieniach ułatwień dostępu. Android pozwala rysować nad paskiem
   stanu tylko takim usługom. Usługa nie odbiera zdarzeń i nie czyta ekranu.
   Zrzut ekranu i blokadę telefonu wykonuje tylko po dotknięciu tych przycisków na wyspie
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

Krój pisma na wyspie to [Inter](https://github.com/rsms/inter), licencja OFL ([treść](licenses/Inter-OFL.txt)).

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
├── data/     repozytorium stanu (każda funkcja ma swój plik `*Part`) i zapis ustawień
├── system/   okno wyspy, zdarzenia telefonu, alarm, odtwarzacze
├── island/   wygląd i animacja wyspy (każda funkcja ma swój plik `*Feature`)
└── ui/       ekran ustawień
```

Nowa funkcja to zwykle: pole w `IslandState`, miejsce w `IslandRank`, część w `data/` i opis `IslandFeature` w `island/`.

## Znane ograniczenia

- Gdy rozmowa jest odłożona, Android ukrywa też nowe wiadomości w tej samej rozmowie. Wszystkie wracają razem po wybranym czasie.
- Systemowe dymki ukrywa opcja „Ukryj systemowe dymki” (Android 13+, potrzebne jest dowolne sparowane urządzenie Bluetooth). Pierwszy dymek z każdej aplikacji może się jeszcze pokazać, a opcję trzeba wyłączyć przed odinstalowaniem, żeby dymki wróciły.
- Przyciski wyciszenia i głośnika w rozmowie ma tylko systemowa aplikacja Telefon.
- Bateria słuchawek pojawia się tylko, gdy słuchawki i system ją udostępniają.
- Sprawdzone urządzenia: zob. [DEVICE_TESTING.md](DEVICE_TESTING.md).
