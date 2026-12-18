# Luma

Polski ekran główny dla Androida 12 lub nowszego, opracowany według „Planu launchera iOS 27” v2 z 15 grudnia 2026 r. Wersja **0.3.0 (3)** jest kompilacją testową. Główny układ projektowano dla telefonu w pionie. [Raport testów i ograniczenia](qa/RAPORT.md) · [Stan 42 zadań](qa/STAN.txt)

<p>
  <img src="qa/screens/capsule.png" width="238" alt="Pulpit z minutnikiem i muzyką">
  <img src="qa/screens/activities.png" width="238" alt="Przypięty odtwarzacz i odliczanie">
  <img src="qa/screens/alerts.png" width="238" alt="Powiadomienia z rozwiniętą grupą">
</p>

Zrzuty pochodzą z testów interfejsu. Telefon pokaże zainstalowane aplikacje i ich prawdziwe nazwy. W testach Robolectric pulpit pod panelami nie jest rozmyty, bo efekt rozmycia działa dopiero na telefonie.

## Wygląd według ramek z planu

- **Pulpit (R01)** ma proporcje pionowe z planu, z siatką podniesioną o 14 dp: widżety od 9,3% wysokości ekranu minus 14 dp, sześć rzędów co 11,6%, pastylka **Szukaj** od 80,1% i dock od 85,8% do 98,6%. Ikona i widżet zaczynają się u góry komórki, a podpis leży tuż pod nią. Paski systemu przesuwają tylko górę siatki i dock, szerokość ikon zostaje bez zmian.
- **Bez wyspy na pulpicie.** Górny wiersz zostaje wolny. Niewidoczne pola pod paskiem systemu, z nazwami **Powiadomienia** i **Narzędzia** dla TalkBack, otwierają oba panele.
- **Tapeta Perła** jest domyślna dla nowych układów. Zapisane układy zachowują wybraną wcześniej tapetę.
- **Font Inter** (OFL 1.1) zastępuje Roboto. Podpisy ikon mają zwykłą grubość i lekki cień. Pastylka **Szukaj** jest jasna i mała. Podczas przesuwania stron pokazuje kropki, a napis wraca płynnie 2 s po zatrzymaniu.
- **Narzędzia (R23)** nie mają tytułu. U góry jest jeden rząd: plus po lewej, a po prawej stan baterii, zębatka **Ustawienia Luma**. Krzyżyka nie ma. Siatka kafelków jest wyśrodkowana, a przełącznik grup leży w prawym marginesie. Tło przepuszcza rozmyty pulpit, włączona latarka ma bursztynowe koło.
- **Rozwinięta jasność i głośność (R26)** to duży suwak na środku i trzy okrągłe akcje pod nim.
- **Powiadomienia (R43)** leżą na rozmytym pulpicie. U góry są data i duży zegar, karty z czasem w prawym górnym rogu są na dole. Wybór Liczba, Stosy i Lista jest pod kartami.

## Nowości w wersji 0.3.0

- **Aktywności** (minutnik, muzyka, skróty z powiadomień) są w narzędziach i w opcjonalnej kapsule nad innymi aplikacjami.
- **Minutnik** otworzysz z narzędzi. Wpisz minuty i sekundy lub wybierz szybki start na 1, 5 lub 15 minut. Pauza, wznowienie i dodanie minuty są dostępne. Pauza jest zapisana lokalnie. Odliczanie korzysta z czasu telefonu. Do budzenia o określonej porze użyj systemowego Zegara.
- **Muzyka** korzysta z sesji Androida. Włącz dostęp do powiadomień i wskaż aplikacje. Gdy dostępnych jest kilka sesji, dotknij przycisku **Wybierz odtwarzacz**. Możesz wrócić do wyboru automatycznego. Przyciski zależą od dostępnych akcji. Pasek jest interaktywny tylko dla utworów ze znaną długością, pozycją i obsługą przewijania.
- **Powiadomienia** mają widoki Liczba, Stosy i Lista. Liczba i odznaki odnoszą się do aktywnych wpisów. Przeciągnij kartę w lewo lub dotknij trzech kropek. **Ukryj w Luma** zachowuje powiadomienie w Androidzie. **Usuń z telefonu** jest dostępne dla usuwalnych wpisów. Treść pozostaje domyślnie ukryta.
- **Profile aplikacji** są rozróżniane w wyszukiwarce i bibliotece A–Z. Przy dostępnym profilu służbowym możesz wyświetlić wyniki osobiste, służbowe lub wszystkie. Historia ostatnich uruchomień dotyczy konta osobistego. Po wyłączeniu lub odinstalowaniu aplikacji jej pole na pulpicie pozostaje zarezerwowane.
- **Narzędzia** pokazują procent jasności okna i głośności multimediów po rozwinięciu suwaka. Przytrzymaj suwak, aby go rozwinąć. Po zmianie urządzenia audio Luma odświeża zakres głośności. Latarka ma skrót do ustawień uprawnień, gdy Android odmówi dostępu do aparatu.
- **Tapety** mają osobny wynik dla pulpitu i blokady. Po zapisaniu pary w Luma wybierz jeden ekran lub oba. Jeśli tylko jedna zmiana się nie powiedzie, użyj **Ponów nieudany zapis**. Brakujące zdjęcie wybierz ponownie.
- **Przywrócenie widżetów** po imporcie lub utracie dostawcy zachowuje miejsce. Dotknij pola **Połącz widżet** i wybierz **Połącz ponownie**. Jeśli rozmiar już nie pasuje, wybierz inny. Anulowanie pozostawia dotychczasowy skrót lub pole. Stare powiązania są zwalniane po udanym zapisie.

## Kolorowe ikony i stosy widżetów

<p>
  <img src="qa/screens/home.png" width="200" alt="Domyślny pulpit">
  <img src="qa/screens/picker.png" width="200" alt="Wybór ikony">
  <img src="qa/screens/stack.png" width="200" alt="Edycja stosu widżetów">
</p>

- **Kolorowe ikony Luma** są włączone przy pierwszym uruchomieniu. 24 autorskie wzory obejmują 60 identyfikatorów pakietów. Zegar pokazuje bieżący czas, a kalendarz dzień i datę. Pozostałe aplikacje zachowują własne grafiki. Lista dopasowań jest w [IconSet.kt](app/src/main/java/pl/hibanax/luma/IconSet.kt).
- Przytrzymaj ikonę i wybierz **Wybierz ikonę**. Możesz wskazać wzór, wybrać **Z aplikacji** lub wrócić do **Auto**. Zatwierdź haczykiem. Zapis dotyczy jednego skrótu w bieżącym profilu. Zmiana grafiki zachowuje nazwę i cel uruchomienia. W innym stylu aplikacja uprzedzi o przełączeniu na kolorowe ikony.
- Aby zmienić cały zestaw, wejdź w **Ustawienia Luma → Dostosuj ikony → Domyślne**. W sekcji **Kolorowe ikony** wybierz **Luma** albo **Z aplikacji**. Zachowane style i pozycje z wersji 0.1.0 i 0.2.0 pozostają bez zmian. Nowy profil dziedziczy wybrany styl.
- **Stosy** obsługują wybór aktywnej karty, zmianę kolejności, dołączanie i wydzielanie kart. Przytrzymaj kartę na pulpicie lub w widoku Dzisiaj, wybierz **Połącz w stos** i dołącz drugi widżet Luma w tym samym rozmiarze. Pozycje możesz przestawiać strzałkami. Haczyk zatwierdza zmiany, krzyżyk je odrzuca. **Wyjmij ze stosu** od razu zapisuje zmianę. Stos może zawierać jedną kartę zdjęcia.

## Pierwsze uruchomienie

1. Zainstaluj podpisany testowy APK na Androidzie. Pakiet ma identyfikator `pl.hibanax.luma`. Jeśli instalujesz z pliku, Android może poprosić o zgodę dla aplikacji otwierającej plik.
2. Wybierz **Otwórz podgląd**. Luma tworzy własny układ z dostępnych aplikacji. Układ One UI pozostaje na miejscu.
3. Aby używać Luma po naciśnięciu Home, przesuń w dół z prawej strony ekranu, dotknij zębatki **Ustawienia Luma**, następnie **Ustaw Luma jako ekran główny**. Potwierdź wybór w Androidzie.
4. **Powrót do One UI** jest dostępny przez **Ustawienia Luma → Wróć do One UI**. Można to też zrobić niezależnie od działania launchera. Na Samsungu otwórz **Ustawienia → Aplikacje → Wybierz aplikacje domyślne → Aplikacja ekranu głównego** i wybierz **Ekran startowy One UI**. Nazwy zależą od wersji systemu.

Przed odinstalowaniem lub zmianą klucza podpisującego wykonaj eksport. Android wymaga zgodności podpisów przy aktualizacji. Klucz testowy nie znajduje się w projekcie.

## Sterowanie

| Cel | Czynność |
|---|---|
| Dzisiaj i biblioteka | Przesuń w prawo na pierwszej stronie lub w lewo na ostatniej. |
| Szukanie | Dotknij **Szukaj** albo przesuń w górę na stronie z ikonami. Wpisz np. „lodz”, aby znaleźć „Łódź”. |
| Powiadomienia i narzędzia | Przeciągnij w dół w dowolnym miejscu pulpitu: lewe 30% szerokości otwiera powiadomienia, reszta narzędzia. Oba panele wysuwają się z góry i chowają do góry po przesunięciu w górę, dotknięciu strzałki na dole lub przycisku Wstecz. Niewidoczne pola w górnych rogach reagują też na dotknięcie i mają nazwy dla TalkBack. |
| Dostosowanie | Przytrzymaj wolne miejsce, wybierz **Edytuj → Dostosuj**. Duże ikony ukrywają podpisy. Kolor i rozmiar można zmienić niezależnie. Zatwierdź haczykiem lub zamknij krzyżykiem. |
| Szkło i ruch | Otwórz **Ustawienia Luma → Wygląd i szkło**. |
| Obrót | Pulpit domyślnie zostaje w pionie. **Ustawienia Luma → Tryb poziomy** włącza obrót. W poziomie strona ma 8 kolumn i 3 rzędy jak na iPadzie. Strona z kafelkiem na granicy 3. i 4. rzędu zostaje w układzie 4 × 6. |
| Ułożenie aplikacji | Przy pierwszym uruchomieniu wszystkie aplikacje trafiają na strony, tyle stron, ile trzeba (najnowsze instalacje pierwsze). **Ustawienia Luma → Ułóż aplikacje od nowa** układa je według użycia z 30 dni (po zgodzie na dostęp do danych o użyciu), daty instalacji albo alfabetycznie. Dock, foldery i widżety zostają. |
| Przenoszenie | Przytrzymaj ikonę: pojawi się dymek z opcjami. Nie puszczaj i przesuń palec, a ikona pójdzie za nim (bez wchodzenia w edycję). Przytrzymana w miejscu 2 s włącza edycję. Trzymana nad środkiem innej ikony tworzy folder lub dodaje do folderu. Zatrzymana chwilę przy jej brzegu rozsuwa ikony: na tej samej stronie przesuwają się w stronę zwolnionego miejsca, z innej strony o jedno pole do pierwszej luki, a z pełnej strony ostatnia przechodzi na następną. Rozsunięte ikony zostają na nowych miejscach, dopóki palec nie zatrzyma się nad innym polem. Folder z jedną aplikacją wraca do zwykłej ikony. Przytrzymaj przy lewym lub prawym brzegu, żeby przejść na sąsiednią stronę. W edycji siatka zmniejsza się pod przyciskami **Edytuj** i ✓. Stuknięcie w tapetę obok ikon kończy edycję. |
| Folder | Dotknij nazwy, by ją zmienić. Przytrzymaj ikonę w folderze i przesuń palec, aby wyjąć ją na pulpit pod palcem. Puszczona bez ruchu pokazuje opcje. |
| Widżety | W edycji wybierz **Dodaj widżet**. Nałóż dwie zgodne karty Luma tego samego rozmiaru. Przewijaj stos w pionie. Widżety zewnętrzne przenoś po włączeniu edycji. |
| Narzędzia | Przytrzymaj kontrolkę, żeby otworzyć szczegóły. Plus włącza edycję. Wybierz kafel, by zmienić rozmiar lub grupę. Przeciągnij na inny kafel, aby zmienić kolejność. |
| Aktywności | Minutnik i muzyka są w narzędziach. Alarm po zablokowaniu telefonu ustaw w aplikacji Zegar. |
| Profile | W narzędziach wybierz bieżący profil. Wielokropek ustawia czas działania. Profil zmienia strony, tapety i wygląd Luma. |
| Tapety | Zapis pary w Luma jest lokalny. Oddzielny przycisk zmienia tapetę telefonu. Zegar i skróty blokady służą do podglądu. |
| Kopia | W ustawieniach wybierz **Eksportuj układ**. Import wymaga potwierdzenia. Po przeniesieniu na inny telefon ponownie wskaż zdjęcia i powiąż widżety. |

## Dane i uprawnienia

Aplikacja nie deklaruje dostępu do internetu, szerokiego odczytu plików ani usługi dostępności. Katalog korzysta z `LauncherApps`. Prywatne profile Androida pozostają poza zakresem. Przy trwałym braku aplikacji pozycja pozostaje zajęta do ręcznego usunięcia. Wyszukiwarka i historia ostatnio uruchamianych aplikacji są lokalne.

- Zgoda na powiadomienia może dać usłudze dostęp do wielu aplikacji. Wybierz źródła w **Ustawienia Luma → Powiadomienia i multimedia**. Domyślna lista jest pusta. Treść alertów domyślnie pozostaje ukryta. Wybór źródeł dotyczy także multimediów. Alerty i okładki są przechowywane w pamięci, bez archiwum.
- Kapsuła poza pulpitem jest opcjonalna. Wymaga roli Home, połączonej usługi powiadomień i zgody na nakładki. Po nadaniu uprawnienia w Androidzie wróć do ustawień Luma i włącz opcję. Dłuższy dotyk nakładki wyłącza ją. Po wykryciu utraty zgody trzeba włączyć opcję ponownie. Nakładka pokazuje skrót do odliczania lub muzyki bez metadanych. System może ukryć okno.
- Latarka prosi o aparat przy użyciu. Jasność dotyczy tylko okna Luma. Ustawienia sieci, Bluetooth i wyciszenia otwiera Android.
- Wybrane zdjęcia trafiają do prywatnego katalogu aplikacji. Kopia JSON zawiera nazwy pakietów, profile, foldery, układ i odniesienia do zdjęć. Chroń plik. Nie zawiera zdjęć, identyfikatorów powiązań widżetów, treści alertów ani historii wyszukiwania. Poprzedniej tapety systemowej Luma nie archiwizuje.

## Budowanie

Wymagane są JDK 21, Android SDK Platform 37.0 i Build Tools 36.0.0. Wskaż SDK przez `ANDROID_HOME` lub lokalny plik `local.properties`. Projekt zawiera Gradle Wrapper 9.3.1 z kontrolą SHA-256. Pierwsze uruchomienie pobiera zależności.

```sh
./gradlew clean assembleDebug testDebugUnitTest lintDebug
```

Na Windows użyj `gradlew.bat`. APK powstaje w `app/build/outputs/apk/debug/app-debug.apk`. Testy zapisują zrzuty w `app/build/screenshots`. W testach 26 wpisów symuluje dopasowane i nierozpoznane aplikacje. Testy używają też symulowanych profili, dostawców widżetów, alertów i odtwarzaczy. Grafiki testowe są oddzielone od 24 kolorowych ikon Luma dołączonych do APK. Test zapisuje też tabelę warstw ikon w `app/build/reports/ikony-testowe.tsv`.

Kod źródłowy korzysta z Kotlin, Jetpack Compose i Android SDK. Układ jest wersjonowany i zapisywany przez `AtomicFile` z dodatkową kopią ostatniego poprawnego stanu. Font Inter 4.1 pochodzi z [projektu Inter](https://github.com/rsms/inter) i jest dołączony na [licencji OFL 1.1](app/src/main/assets/Inter-OFL.txt). Tapety i znak Luma powstają z własnych kształtów. W pakiecie nie ma ilustracji ani fontów Apple.
