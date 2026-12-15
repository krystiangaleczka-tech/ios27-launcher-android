# Luma

Polski ekran główny dla Androida 12 lub nowszego, opracowany według „Planu launchera iOS 27” v2 z 15 grudnia 2026 r. Wersja **0.1.0 (1)** jest kompilacją testową. Główny układ projektowano dla telefonu w pionie. [Raport testów i ograniczenia](qa/RAPORT.md).

## Pierwsze uruchomienie

1. Zainstaluj podpisany testowy APK na Androidzie. Pakiet ma identyfikator `pl.hibanax.luma`. Jeśli instalujesz z pliku, Android może poprosić o zgodę dla aplikacji otwierającej plik.
2. Wybierz **Otwórz podgląd**. Luma tworzy własny układ z dostępnych aplikacji. Układ One UI pozostaje na miejscu.
3. Aby używać Luma po naciśnięciu Home, dotknij czarnej kapsuły u góry, następnie **Ustaw Luma jako ekran główny**. Potwierdź wybór w Androidzie. Podczas odliczania lub słuchania muzyki ustawienia otworzysz również przez prawy górny przycisk.
4. **Powrót do One UI** jest dostępny przez **Ustawienia Luma → Wróć do One UI**. Można to też zrobić niezależnie od działania launchera. Na Samsungu otwórz **Ustawienia → Aplikacje → Wybierz aplikacje domyślne → Aplikacja ekranu głównego** i wybierz **Ekran startowy One UI**. Nazwy zależą od wersji systemu.

Przed odinstalowaniem lub zmianą klucza podpisującego wykonaj eksport. Android wymaga zgodności podpisów przy aktualizacji. Klucz testowy nie znajduje się w projekcie.

## Sterowanie

| Cel | Czynność |
|---|---|
| Dzisiaj i biblioteka | Przesuń w prawo na pierwszej stronie lub w lewo na ostatniej. |
| Szukanie | Dotknij **Szukaj** albo przesuń w dół od środka. Wpisz np. „lodz”, aby znaleźć „Łódź”. |
| Powiadomienia i narzędzia | Przeciągnij w dół poniżej paska systemu po lewej lub prawej. Dostępne są też przyciski w rogach. |
| Dostosowanie | Przytrzymaj wolne miejsce, wybierz **Edytuj → Dostosuj**. Duże ikony ukrywają podpisy. Kolor i rozmiar można zmienić niezależnie. Zatwierdź haczykiem lub zamknij krzyżykiem. |
| Szkło i ruch | Otwórz **Ustawienia Luma → Wygląd i szkło**. |
| Przenoszenie | Przytrzymaj ikonę i wybierz edycję. Przeciągnij skrót na inny, aby utworzyć folder. Przytrzymaj przy brzegu, żeby przejść na sąsiednią stronę. |
| Folder | Dotknij nazwy, by ją zmienić. Przytrzymaj ikonę w folderze, żeby wyjąć ją na pulpit. |
| Widżety | W edycji wybierz **Dodaj widżet**. Nałóż dwie zgodne karty Luma tego samego rozmiaru. Przewijaj stos w pionie. Widżety zewnętrzne przenoś po włączeniu edycji. |
| Narzędzia | Przytrzymaj kontrolkę, żeby otworzyć szczegóły. Plus włącza edycję. Wybierz kafel, by zmienić rozmiar lub grupę. Przeciągnij na inny kafel, aby zmienić kolejność. |
| Aktywności | Przytrzymaj kapsułę. Minutnik odlicza na pulpicie. Alarm po zablokowaniu telefonu ustaw w aplikacji Zegar. |
| Profile | W narzędziach wybierz bieżący profil. Wielokropek ustawia czas działania. Profil zmienia strony, tapety i wygląd Luma. |
| Tapety | Zapis pary w Luma jest lokalny. Oddzielny przycisk zmienia tapetę telefonu. Zegar i skróty blokady służą do podglądu. |
| Kopia | W ustawieniach wybierz **Eksportuj układ**. Import wymaga potwierdzenia. Po przeniesieniu na inny telefon ponownie wskaż zdjęcia i powiąż widżety. |

## Dane i uprawnienia

Aplikacja nie deklaruje dostępu do internetu, szerokiego odczytu plików ani usługi dostępności. Katalog korzysta z `LauncherApps`. Prywatne profile Androida pozostają poza zakresem. Przy trwałym braku aplikacji pozycja pozostaje zajęta do ręcznego usunięcia. Wyszukiwarka i historia ostatnio uruchamianych aplikacji są lokalne.

- Zgoda na powiadomienia może dać usłudze dostęp do wielu aplikacji. Wybierz źródła w **Ustawienia Luma → Powiadomienia i multimedia**. Domyślna lista jest pusta. Treść alertów domyślnie pozostaje ukryta. Wybór źródeł dotyczy także multimediów. Alerty i okładki są przechowywane w pamięci, bez archiwum.
- Kapsuła poza pulpitem jest opcjonalna. Wymaga roli Home, połączonej usługi powiadomień i zgody na nakładki. Po nadaniu uprawnienia w Androidzie wróć do ustawień Luma i włącz opcję. Dłuższy dotyk nakładki wyłącza ją. System może ukryć okno.
- Latarka prosi o aparat przy użyciu. Jasność dotyczy tylko okna Luma. Ustawienia sieci, Bluetooth i wyciszenia otwiera Android.
- Wybrane zdjęcia trafiają do prywatnego katalogu aplikacji. Kopia JSON zawiera nazwy pakietów, profile, foldery, układ i odniesienia do zdjęć. Chroń plik. Nie zawiera zdjęć, identyfikatorów powiązań widżetów, treści alertów ani historii wyszukiwania. Poprzedniej tapety systemowej Luma nie archiwizuje.

## Budowanie

Wymagane są JDK 21, Android SDK Platform 37.0 i Build Tools 36.0.0. Wskaż SDK przez `ANDROID_HOME` lub lokalny plik `local.properties`. Projekt zawiera Gradle Wrapper 9.3.1 z kontrolą SHA-256. Pierwsze uruchomienie pobiera zależności.

```sh
./gradlew clean assembleDebug testDebugUnitTest lintDebug
```

Na Windows użyj `gradlew.bat`. APK powstaje w `app/build/outputs/apk/debug/app-debug.apk`. Testy zapisują zrzuty w `app/build/screenshots`. Zestaw 23 fikcyjnych aplikacji i ich ikony występują tylko w testach. Rzeczywisty telefon dostarcza własną listę oraz ikony.

Kod źródłowy korzysta z Kotlin, Jetpack Compose i Android SDK. Układ jest wersjonowany i zapisywany przez `AtomicFile` z dodatkową kopią ostatniego poprawnego stanu. Roboto pochodzi z [Google Fonts](https://github.com/google/fonts/tree/main/ofl/roboto) i jest dołączone na [licencji OFL 1.1](app/src/main/assets/Roboto-OFL.txt). Tapety i znak Luma powstają z własnych kształtów. W pakiecie nie ma ilustracji ani fontów Apple.
