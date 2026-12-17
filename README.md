# Luma

Polski ekran główny dla Androida 12 lub nowszego, opracowany według „Planu launchera iOS 27” v2 z 15 grudnia 2026 r. Wersja **0.4.1 (5)** jest kompilacją testową. Główny układ projektowano dla telefonu w pionie. [Raport testów i ograniczenia](qa/RAPORT.md) · [Stan 42 zadań](qa/STAN.txt)

<p>
  <img src="qa/screens/home.png" width="238" alt="Pulpit z tapetą Perła i dopasowanymi podpisami">
  <img src="qa/screens/tools-music.png" width="238" alt="Narzędzia z muzyką i dwoma suwakami">
  <img src="qa/screens/alert-actions.png" width="238" alt="Powiadomienia z odsłoniętymi opcjami">
</p>

Zrzuty pochodzą z testów interfejsu. Po instalacji zobaczysz własne aplikacje, powiadomienia i odtwarzacze.

## Co zmieniło się w 0.4.1

<p>
  <img src="qa/screens/gestures.png" width="238" alt="Mapa ruchu z prawego rogu i minimalny margines 36 dp">
  <img src="qa/screens/brightness-auto.png" width="238" alt="Automatyczna jasność telefonu">
  <img src="qa/screens/recovery.png" width="238" alt="Dostęp do ustawień i poprzedniego zapisu układu">
</p>

### Strefy gestów

Wybierz **Ustawienia Luma → Strefy gestów**. Przeciągnij palcem w dół od dzwonka, lupy albo zębatki. Przesuń w bok na siatce, aby sprawdzić gest zmiany strony. Ekran pokaże punkt początkowy i rozpoznany kierunek. W trakcie próby panele pozostaną zamknięte.

**Auto** uwzględnia obszar zgłoszony przez Androida, w tym paski, wycięcie i krawędzie nawigacji. Jeśli przy powrocie gestem Wstecz przesuwasz też stronę, wypróbuj **24 dp** lub **36 dp**. Każda strona zachowuje co najmniej margines systemowy. Haczyk zapisuje wybór dla bieżącego profilu, a krzyżyk anuluje. Dotknięcie rogu nadal otwiera panel. Android może przejąć ruch, zanim dotyk trafi do Lumy. Mapa mierzy tylko przekazane zdarzenia. Wartości ze zrzutu pochodzą z symulacji.

### Odzyskiwanie i dostęp

W **Ustawienia Luma → Odzyskiwanie i dostęp** dotknij **Poprzedni zapis**, porównaj liczbę stron, widżetów i profili, a następnie wybierz **Przywróć układ** lub **Anuluj**. Luma przechowuje jedną poprzednią kopię lokalną. Każdy zapis może ją zastąpić, także po zmianie strony. Trwający minutnik i aktualna historia pozostają na miejscu. Widżet Androida zachowuje powiązanie tylko wtedy, gdy nadal ma ten sam identyfikator i dostawcę. Do przechowywania układu na dłużej użyj eksportu.

- **Wczytaj z pliku** pozwala wrócić do wcześniejszego eksportu. Jeśli obie kopie lokalne są uszkodzone, w trybie bezpiecznym użyj **Wczytaj kopię**.
- **Odłącz w Luma** po potwierdzeniu czyści wybór źródeł, wyłącza wyświetlanie treści i nakładkę. Powiadomienia zostają w telefonie. Aby cofnąć uprawnienie systemowe, dotknij jego nazwy i zmień je w Androidzie.
- **Zmień ekran główny** otwiera wybór launchera w Androidzie. Z aktywnej wyspy można też otworzyć ustawienia Lumy przez menu czynności czytnika ekranu. Wyłączenie animacji w Androidzie jest uwzględniane po powrocie do aplikacji.

### Wyspa, jasność i dźwięk

- Przesuń pływającą kapsułę w bok, by schować ją do powrotu na pulpit, np. przy filmie w małym oknie. Długie przytrzymanie wyłącza nakładkę. Po ponownym uruchomieniu usługi może wrócić odliczanie z aktualnego zapisu. System decyduje, czy wyświetli okno. Luma rezygnuje z nakładki po zgłoszeniu ukrycia lub przy błędzie dodawania okna.
- Nad aparatem i ustawieniami systemowymi otwieranymi z narzędzi Lumy nakładka ustępuje do powrotu. Podczas blokady Luma usuwa z pamięci dane alertów i sesji. Obsługa PIN-u i biometrii należy do Androida.
- W rozwiniętym suwaku widać, kiedy jasnością zarządza telefon. Po ręcznej zmianie procent dotyczy tylko okna Lumy. **Jasność telefonu** przywraca tryb systemowy, także automatyczny. Przy zmianie urządzeń audio Luma ponownie sprawdza dostępny zakres głośności. Etykieta Bluetooth informuje o dostępności urządzenia.

## Szkło i kontrolki po 0.4.1

Przełącznik, suwak i wybór segmentu zachowują się jak w LiquidGlassKit, a szkło rysuje metoda z gałęzi Codexa. Numer wersji pozostaje 0.4.1 (5).

- **Przełącznik** ma tor 63 × 28 dp i białą gałkę 37 × 24 dp. Pod palcem gałka rośnie do 58 × 38 dp i staje się przezroczysta, więc widać przez nią tor. Dotknięcie przełącza. Przeciągnięcie przełącza po dojściu do drugiego końca albo, jeśli palec tam nie dotarł, po jego puszczeniu. Za końcem toru gałka stawia sprężysty opór.
- **Suwak** ma tor 6 dp i taką samą gałkę. Za krańcem zakresu tor wydłuża się i zwęża za palcem. Telefon daje lekki sygnał na początku i mocniejszy na końcu zakresu.
- **Wybór segmentu**, np. Jasny, Ciemny i Auto, spoczywa jako biała pigułka. Przeciągnięta unosi się jako przezroczysta soczewka, rozciąga zgodnie z ruchem i łączy z poprzednim położeniem jak kropla.
- Dwie soczewki przy zbliżeniu łączą się jedną gładką powierzchnią, bez szwu na styku.
- Szkło rysuje metoda z gałęzi `codex/liquid-glass`. Środek wypełnia rozmyta tapeta, a siatka wzdłuż obrysu ugina ją przy brzegu i rozdziela barwy. Światło krawędzi leży nad treścią. Ten sam kod działa od Androida 12. Szkło na panelach, np. kafelki narzędzi, nie pobiera już tapety, więc jest ciemniejsze i bardziej jednolite.
- **Centrum sterowania** może mieć własne szkło. Włącz **Ustawienia Luma → Wygląd i szkło → Centrum sterowania → Własne szkło**. Wybierz tryb **Pełne**, **Proste** albo **Jednolite** i ustaw krycie, załamanie, rozmycie oraz rozszczepienie barw. W trybie Pełne kafelki załamują tapetę pod panelem, więc suwaki zmieniają ich wygląd. Ustawienia dotyczą tylko centrum sterowania i bieżącego profilu. Po wyłączeniu przełącznika centrum wygląda jak reszta Lumy. Opcja **Ogranicz przezroczystość** obejmuje także centrum sterowania.

<p>
  <img src="qa/screens/glass-center.png" width="238" alt="Sekcja Centrum sterowania z trybami i czterema suwakami">
  <img src="qa/screens/tools-glass.png" width="238" alt="Centrum sterowania z własnym pełnym szkłem">
</p>

Przy opcjach **Ogranicz ruch**, **Proste szkło** i **Ogranicz przezroczystość** gałki pozostają białe i nie rosną, a wybór segmentu nie unosi się.

## Szkło w wersji 0.4.0

Otwórz **Ustawienia Luma → Wygląd i szkło**. Przeciągnij soczewkę po liniach. Dotknij wzoru, by przełączyć się między tapetą i szachownicą. Po puszczeniu soczewka wróci do środka. Ustawienia są osobne dla każdego profilu. Haczyk zapisuje, krzyżyk anuluje. Przycisk **Przywróć ustawienia szkła** przywraca cztery suwaki do wartości początkowych.

<p>
  <img src="qa/screens/glass.png" width="238" alt="Podgląd szkła na tapecie i cztery suwaki">
  <img src="qa/screens/glass-grid.png" width="238" alt="Soczewka przesunięta na szachownicy">
  <img src="qa/screens/glass-simple.png" width="238" alt="Wariant uproszczony i opcje dostępności">
</p>

| Ustawienie | Co zmienia |
|---|---|
| Krycie szkła | Ilość jasnego lub ciemnego zabarwienia. Domyślnie 36%. |
| Załamanie światła | Stopień ugięcia linii przy krawędzi. Domyślnie 86%. Przy 0% nie ma rozdzielenia kolorów. |
| Rozmycie szkła | Miękkość obrazu pod powierzchnią. Domyślnie 64%. Pełne panele zachowują dodatkowe rozmycie pod tekstem. |
| Rozszczepienie barw | Szerokość barwnego obrysu przy załamaniu. Domyślnie 57%. |
| Proste szkło | Lżejsza warstwa z próbką tła i obrysem, bez soczewki i sprężystych odblasków. |
| Ogranicz ruch | Wyłącza sprężynowanie i refleks pod palcem. Nadal możesz przesuwać kontrolki. |
| Ogranicz przezroczystość | Jednolite tło ma pierwszeństwo przed pozostałymi opcjami szkła. |

Przytrzymaj „Szukaj” i przesuń palec. Refleks podąża za gestem, a powierzchnia odkształca się w kierunku ruchu. Przeciągnij przełącznik lub wybór motywu w poziomie. Zachowanie kontrolek opisuje sekcja powyżej. Na pulpicie efekt obejmuje też dock, foldery i opcjonalny styl ikon **Szklane**. Zwykłe kolorowe ikony pozostają domyślne.

Luma rysuje materiał własnym kodem na podstawie własnej tapety i elementów sterujących. Po 0.4.1 używa metody z gałęzi `codex/liquid-glass`: rozmyty środek i siatka wzdłuż obrysu, która ugina tapetę przy brzegu. Ten sam kod działa od Androida 12, także na zrzutach z testów. Efekt pozostaje wewnątrz launchera. [Jak działa szkło i jak je sprawdzić](qa/SZKLO.md).

## Co wypróbować w wersji 0.4.0

- **Przesuń palcem po „Szukaj”** w prawo do dalszych stron lub w lewo do wcześniejszych. Kropki pokazują położenie w aktywnym profilu. Puszczenie palca zatwierdza stronę. Krótkie dotknięcie otwiera wyszukiwarkę. W trybie edycji przycisk otwiera listę stron.
- **Przeciągnij w dół pod paskiem stanu** po lewej do powiadomień lub po prawej do narzędzi. Wróć palcem do miejsca rozpoczęcia, aby zrezygnować. Aby włączyć widoczne przyciski, otwórz **Ustawienia Luma → Wygląd i szkło → Pokaż skróty w rogach**.
- **Dopasuj podpisy** w tym samym menu. Tryb **Auto** ocenia tło pod każdym podpisem. Możesz wymusić jasny lub ciemny tekst. Wybór, widoczność przycisków i ograniczenia efektów są zapisywane w profilu.
- **Przytrzymaj wyspę** nad pulpitem. Panel rozwija się od jej krawędzi. Przy szerokim lub bocznym wycięciu wyspa przechodzi pod pasek. Wyłączenie ruchu pomija animację rozwinięcia. Do przełączania stron i kart stosu można użyć akcji dostępności.
- **Przesuń powiadomienie w lewo** lub dotknij trzech kropek. „Ukryj w Luma” zostawia wpis w systemie do końca połączenia z usługą. „Usuń z telefonu” wymaga dotknięcia i pojawia się tylko dla usuwalnych wpisów. Zmiana wpisu zamyka jego stare opcje.
- **Ustaw jasność lub głośność** dotknięciem albo przeciągnięciem dużego suwaka. Zmiana jasności dotyczy okna launchera. Przycisk „Jasność telefonu” przywraca ustawienie systemowe.

<p>
  <img src="qa/screens/capsule.png" width="238" alt="Minutnik i muzyka nad pulpitem">
  <img src="qa/screens/activities.png" width="238" alt="Przypięty odtwarzacz i odliczanie">
  <img src="qa/screens/brightness.png" width="238" alt="Duży suwak jasności Luma">
</p>

## Wygląd według planu

- **Pulpit R01** ma dwa widżety, sześć rzędów i osobny dock. Systemowe paski i obszary dotyku mogą przesunąć siatkę. Przy braku informacji o wycięciu przyjmujemy środek górnego paska.
- **Tapeta Perła** jest domyślna dla nowych układów. Aktualizacja zachowuje dotychczasowe tło. Aby wypróbować nowe, wybierz **Ustawienia Luma → Tapety i blokada → Pulpit → Perła → Zapisz parę w Luma**.
- **Font Inter** na licencji OFL 1.1 obsługuje polskie litery i cyfry o równych szerokościach. Domyślne ikony pozostają kolorowe.
- **Narzędzia R23, duże suwaki R26 i powiadomienia R43** korzystają ze wspólnej rozmytej kopii tapety. Pod kartami nie widać ikon pulpitu. Po włączeniu opcji **Ogranicz przezroczystość** tło jest jednolite.

## Nowości w wersji 0.3.0

- **Kapsuła aktywności** pokazuje minutnik, muzykę i dostępne skróty z powiadomień o połączeniach lub nawigacji. Druga aktywność pojawia się obok na ekranie szerszym niż 365 dp, jeśli jest miejsce między wycięciem a ikonami systemu. Przytrzymaj kapsułę, żeby zobaczyć listę. **Przypnij** ustawia wybraną aktywność jako pierwszą do jej zakończenia. Rozwinięty panel zamkniesz strzałką w jego dolnym wierszu, przyciskiem Wstecz lub przesunięciem panelu w górę.
- **Minutnik** otworzysz z narzędzi albo po przytrzymaniu kapsuły. Wpisz minuty i sekundy lub wybierz szybki start na 1, 5 lub 15 minut. Pauza, wznowienie i dodanie minuty są dostępne także w panelu aktywności. Pauza jest zapisana lokalnie. Odliczanie korzysta z czasu telefonu. Do budzenia o określonej porze użyj systemowego Zegara.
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
3. Aby używać Luma po naciśnięciu Home, dotknij czarnej kapsuły u góry, następnie **Ustaw Luma jako ekran główny**. Potwierdź wybór w Androidzie. Podczas odliczania lub słuchania muzyki ustawienia otworzysz również zębatką w narzędziach. Przesuń w dół z prawego górnego rogu.
4. **Powrót do One UI** jest dostępny przez **Ustawienia Luma → Wróć do One UI**. Można to też zrobić niezależnie od działania launchera. Na Samsungu otwórz **Ustawienia → Aplikacje → Wybierz aplikacje domyślne → Aplikacja ekranu głównego** i wybierz **Ekran startowy One UI**. Nazwy zależą od wersji systemu.

Przed odinstalowaniem lub zmianą klucza podpisującego wykonaj eksport. Android wymaga zgodności podpisów przy aktualizacji. Klucz testowy nie znajduje się w projekcie.

## Sterowanie

| Cel | Czynność |
|---|---|
| Dzisiaj i biblioteka | Przesuń w prawo na pierwszej stronie lub w lewo na ostatniej. |
| Szukanie | Dotknij **Szukaj** albo przesuń w dół od środka. Wpisz np. „lodz”, aby znaleźć „Łódź”. |
| Powiadomienia i narzędzia | Przeciągnij w dół poniżej paska systemu po lewej lub prawej. Te same rogi reagują też na dotknięcie i mają nazwy dla TalkBack. |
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
- Kapsuła poza pulpitem jest opcjonalna. Wymaga roli Home, połączonej usługi powiadomień i zgody na nakładki. Po nadaniu uprawnienia w Androidzie wróć do ustawień Luma i włącz opcję. Dłuższy dotyk nakładki wyłącza ją. Po wykryciu utraty zgody trzeba włączyć opcję ponownie. Nakładka pokazuje skrót do odliczania lub muzyki bez metadanych. System może ukryć okno.
- Latarka prosi o aparat przy użyciu. Jasność dotyczy tylko okna Luma. Ustawienia sieci, Bluetooth i wyciszenia otwiera Android.
- Wybrane zdjęcia trafiają do prywatnego katalogu aplikacji. Kopia JSON zawiera nazwy pakietów, profile, foldery, układ i odniesienia do zdjęć. Chroń plik. Nie zawiera zdjęć, identyfikatorów powiązań widżetów, treści alertów ani historii wyszukiwania. Poprzedniej tapety systemowej Luma nie archiwizuje.

[Pomiary na urządzeniu i ograniczenia danych ADB](qa/POMIARY.md)

## Budowanie

Wymagane są JDK 21, Android SDK Platform 37.0 i Build Tools 36.0.0. Wskaż SDK przez `ANDROID_HOME` lub lokalny plik `local.properties`. Projekt zawiera Gradle Wrapper 9.3.1 z kontrolą SHA-256. Pierwsze uruchomienie pobiera zależności.

```sh
./gradlew clean assembleDebug testDebugUnitTest lintDebug
```

Dodatkowe próby po zamknięciu procesu uruchomisz w Bash poleceniami `qa/widget-restart.sh` oraz `qa/timer-restart.sh`. Każdy skrypt sprawdza zapis w jednym procesie i odtworzenie w drugim. Szczegóły znajdziesz w [raporcie](qa/RAPORT.md).

Na Windows użyj `gradlew.bat`. APK powstaje w `app/build/outputs/apk/debug/app-debug.apk`. Testy zapisują zrzuty w `app/build/screenshots`. W testach 26 wpisów symuluje dopasowane i nierozpoznane aplikacje. Testy używają też symulowanych profili, dostawców widżetów, alertów i odtwarzaczy. Grafiki testowe są oddzielone od 24 kolorowych ikon Luma dołączonych do APK. Test zapisuje też tabelę warstw ikon w `app/build/reports/ikony-testowe.tsv`.

Kod źródłowy korzysta z Kotlin, Jetpack Compose i Android SDK. Układ jest wersjonowany i zapisywany przez `AtomicFile` z dodatkową kopią ostatniego poprawnego stanu. Font Inter 4.1 pochodzi z [projektu Inter](https://github.com/rsms/inter) i jest dołączony na [licencji OFL 1.1](app/src/main/assets/Inter-OFL.txt). Tapety i znak Luma powstają z własnych kształtów. W pakiecie nie ma ilustracji ani fontów Apple.
