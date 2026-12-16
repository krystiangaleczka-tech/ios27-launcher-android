# Luma

Polski ekran główny dla Androida 12 lub nowszego, opracowany według „Planu launchera iOS 27” v2 z 15 grudnia 2026 r. Wersja **0.2.0 (2)** jest kompilacją testową. Główny układ projektowano dla telefonu w pionie. [Raport testów i ograniczenia](qa/RAPORT.md) · [Stan 42 zadań](qa/STAN.txt)

<p>
  <img src="qa/screens/home.png" width="238" alt="Pulpit z pełnokolorowymi ikonami">
  <img src="qa/screens/picker.png" width="238" alt="Wybór ikony jednej aplikacji">
  <img src="qa/screens/stack.png" width="238" alt="Edycja stosu widżetów">
</p>

Zrzuty pochodzą z testów interfejsu. Telefon pokaże zainstalowane aplikacje i ich prawdziwe nazwy.

## Co zmienia wersja 0.2.0

- **Kolorowe ikony Luma** są włączone przy pierwszym uruchomieniu. 24 autorskie wzory obejmują 60 identyfikatorów pakietów. Zegar pokazuje bieżący czas, a kalendarz dzień i datę. Pozostałe aplikacje zachowują własne grafiki. Lista dopasowań jest w [IconSet.kt](app/src/main/java/pl/hibanax/luma/IconSet.kt).
- Przytrzymaj ikonę i wybierz **Wybierz ikonę**. Możesz wskazać wzór, wybrać **Z aplikacji** lub wrócić do **Auto**. Zatwierdź haczykiem. Zapis dotyczy jednego skrótu w bieżącym profilu. Zmiana grafiki zachowuje nazwę i cel uruchomienia. W innym stylu aplikacja uprzedzi o przełączeniu na kolorowe ikony.
- Aby zmienić cały zestaw, wejdź w **Ustawienia Luma → Dostosuj ikony → Domyślne**. W sekcji **Kolorowe ikony** wybierz **Luma** albo **Z aplikacji**. Zachowane style i pozycje z wersji 0.1.0 pozostają bez zmian. Nowy profil dziedziczy wybrany styl.
- **Stosy** obsługują wybór aktywnej karty, zmianę kolejności, dołączanie i wydzielanie kart. Przytrzymaj kartę na pulpicie lub w widoku Dzisiaj, wybierz **Połącz w stos** i dołącz drugi widżet Luma w tym samym rozmiarze. Pozycje możesz przestawiać strzałkami. Haczyk zatwierdza zmiany, krzyżyk je odrzuca. **Wyjmij ze stosu** od razu zapisuje zmianę. Stos może zawierać jedną kartę zdjęcia.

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

Na Windows użyj `gradlew.bat`. APK powstaje w `app/build/outputs/apk/debug/app-debug.apk`. Testy zapisują zrzuty w `app/build/screenshots`. W testach 26 wpisów symuluje dopasowane i nierozpoznane aplikacje. Ich grafiki testowe są oddzielone od 24 kolorowych ikon Luma dołączonych do APK. Test zapisuje też tabelę warstw ikon w `app/build/reports/ikony-testowe.tsv`.

Kod źródłowy korzysta z Kotlin, Jetpack Compose i Android SDK. Układ jest wersjonowany i zapisywany przez `AtomicFile` z dodatkową kopią ostatniego poprawnego stanu. Roboto pochodzi z [Google Fonts](https://github.com/google/fonts/tree/main/ofl/roboto) i jest dołączone na [licencji OFL 1.1](app/src/main/assets/Roboto-OFL.txt). Tapety i znak Luma powstają z własnych kształtów. W pakiecie nie ma ilustracji ani fontów Apple.
