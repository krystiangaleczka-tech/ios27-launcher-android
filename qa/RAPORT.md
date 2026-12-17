# Luma 0.4.1 (5) • wyniki prób

[Stan 42 zadań](STAN.txt) · [Pomiary na telefonie](POMIARY.md) · [Instrukcja w README](../README.md)

Wersja testowa obejmuje **33 z 42 zadań** po lokalnych próbach T24 i T27. Dla T32, T35 i T38 zakończono część prac. Do odbioru wymagane są fizyczne urządzenia. Stan odzwierciedla wyniki testów w symulacji.

- **113 testów aplikacji zaliczonych** po uwzględnieniu powtórek zmienionych scenariuszy. W pierwszym przebiegu Robolectric na API 31 nie nadał prywatnej zgody AndroidX. Zweryfikowano deklarację w manifeście i odtworzono w teście nadanie uprawnienia przy instalacji. W obsłudze przesunięć wyspy pozostawiono Androidowi obsługę kliknięć i przytrzymania. Ponownie sprawdzono gesty i pojedyncze dotknięcie oraz uruchomiono test interfejsu dostępności Androida. Nie dodano żadnych uprawnień do APK.
- **62 zrzutów interfejsu** w testach z danymi demonstracyjnymi. Zestaw obejmuje 32 kombinacje wyglądu ikon. Zmienna godzina i bateria mogą różnić się między uruchomieniami.
- **APK na Androida 12+** ma podpis v2, wyrównanie do stron 16 KB i certyfikat zgodny z wydaniami 0.1.0–0.4.0 z tego środowiska. Lint w trybie offline zakończył się bez uwag. Instalacja aktualizacji na telefonie wymaga osobnego sprawdzenia.

## Szkło centrum sterowania

Centrum sterowania może mieć własne szkło, ustawiane w sekcji **Centrum sterowania** ekranu **Wygląd i szkło**. Dostępne są trzy tryby (Pełne, Proste, Jednolite) i cztery suwaki. Bez tej opcji centrum wygląda tak jak wcześniej. [Opis w README](../README.md#szkło-i-kontrolki-po-041)

- **123 testy zaliczone** w pełnym przebiegu `testDebugUnitTest`, bez błędów i pominięć. Doszły dwa testy. Pierwszy sprawdza zapis, odczyt starszego pliku bez nowego pola, odrzucenie wartości spoza zakresu i przeniesienie ustawień do centrum sterowania. Drugi przechodzi przez sekcję w ustawieniach. Sprawdza, że suwaki zmieniają tylko centrum, tryby ukrywają lub wyłączają suwaki, a zapis trafia do profilu. Na koniec potwierdza, że w trybie Jednolite kafelek ma samą ciemną barwę.
- Doszły dwa zrzuty, `glass-center` i `tools-glass`. Odświeżono `glass-simple`, bo pod opcją Proste szkło widać nową sekcję. Pozostałe zrzuty różnią się od zapisanych tylko wskazówkami zegara i godziną, więc ich nie podmieniono.
- Lint z dostępem do sieci zgłosił tylko 6 ostrzeżeń o nowszych wersjach zależności i Gradle. Podpisany APK 0.4.1 (5) nie zawiera tej zmiany.
- W trybie Pełne kafelki pobierają tapetę jak szkło poza panelem. Pod panelem leży jej rozmyta kopia, więc przy małym rozmyciu kafelek pokazuje ostrzejszą tapetę niż jego otoczenie. Bez własnego szkła kafelki nadal nie pobierają tapety, a suwaki załamania, rozmycia i rozszczepienia ich nie zmieniają.
- Na telefonie trzeba sprawdzić płynność panelu z pełnym szkłem na wszystkich kafelkach.

## Szkło po 0.4.1

Trzy zmiany bez nowego numeru wersji. Szkło rysuje metoda z gałęzi `codex/liquid-glass` (PR #2) zamiast shadera AGSL i osobnego wariantu programowego. Łączenie soczewek używa wielomianowej gładkiej sumy z LiquidGlassKit. Przełącznik, suwak i wybór segmentu mają wymiary, sprężyny i sygnały dotykowe z tego projektu. [Opis w README](../README.md#szkło-i-kontrolki-po-041) · [Jak działa szkło](SZKLO.md)

- **121 testów zaliczonych** w pełnym przebiegu `testDebugUnitTest`, bez błędów i pominięć. Testy szkła rysują ten sam kod co aplikacja. Od 0.4.1 doszło osiem testów: trzy dla łączenia soczewek, jeden dla toru pod przezroczystą gałką, dwa dla przeciągania przełącznika, jeden dla obrysu z krzywych i jeden dla szkła bez tapety.
- Trzy testy szkła mają inne kryteria niż przy shaderze. Siatka tylko dodaje światło, więc na czystej bieli bez barwy krawędź nie jest widoczna. Test sprawdza ją tam, gdzie szkło nie jest białe. Rozciągniętą pigułkę porównujemy z jedną dłuższą pigułką, bo ukośna poświata zmienia jasność wzdłuż brzegu. Odłączona kropla może różnić się od osobnej soczewki o kilka poziomów jasności, bo siatka próbkuje oba obrysy w innych miejscach.
- **Odświeżono wszystkie 15 zrzutów** w `qa/screens`. Wcześniejsza wersja tej sekcji błędnie podawała, że poza czterema zrzutami zmieniły się tylko zegar i data. Na `alerts` i `alert-actions` zmieniła się też pigułka wyboru.
- Lint z dostępem do sieci zgłosił tylko 6 ostrzeżeń o nowszych wersjach zależności i Gradle. Podpisany APK 0.4.1 (5) nie zawiera tych zmian.
- Skrypt `qa/glass.py` uruchamiał w Skia usunięty shader, więc usunięto go razem z opisem.
- Na telefonie trzeba jeszcze sprawdzić wygląd i płynność siatki na GPU, siłę sygnałów dotykowych i sprężyny.

## Zmiany w 0.4.1

| Zadanie | Wynik lokalny | Co wymaga urządzenia |
|---|---|---|
| T24 | Zmiana systemowych marginesów w trakcie pracy, panel otwierany przyciskiem oraz gestem, automatyka jasności, przywrócenie jasności systemowej i zmiana zakresu głośności po przejściu między USB i Bluetooth. Przy stałej głośności suwak znika. | Nawigacja przyciskami w One UI, jasność pod wpływem oświetlenia i rzeczywiste urządzenia audio. |
| T27 | Odliczanie odtworzone w drugim procesie usługi przed utworzeniem pulpitu. Ukrycie gestem lub przez system pozostaje w mocy do powrotu do Lumy. Odwołanie zgody wyłącza nakładkę. Akcja odtwarzacza wymaga ważnej sesji i dotknięcia. | Polityka nakładek w chronionych oknach i zachowanie w trybie PiP. |
| T32 | Po wygaszeniu ekranu znikają alerty, okno i sesje. Wybudzenie za blokadą nie ujawnia danych. Po powrocie z aparatu i ustawień otwartych z Lumy zachowano poprzednią stronę. | Wybudzenie na Samsungu, PIN, biometria, aparat z blokady i PiP. |
| T35 | Przywracanie z kopii po potwierdzeniu, anulowanie, uszkodzone pliki, ograniczenie ruchu, tekst 150%, odłączenie źródeł i cofnięcie zgód. Test odczytał nazwy przycisków i ich elementów podrzędnych przez AccessibilityNodeProvider. Po przeniesieniu etykiety wyspy na jej przycisk otworzył narzędzia, zamknął je, zmienił stronę i przeszedł z aktywnego minutnika do ustawień odzyskiwania bez przesunięć i przytrzymań. | Faktyczny odsłuch w TalkBack, powiększenie obrazu i powrót do One UI. |
| T38 | Mapa trzech stref, anulowanie, trwałość ustawień, odrzucenie niewłaściwych danych importu i 96 wariantów geometrii. Próby z asymetrycznymi krawędziami oraz dolnym paskiem 48 dp. | Pomiar stref zastrzeżonych przez One UI przy różnych ustawieniach czułości gestu Wstecz. |

**T34** pozostaje otwarte. W logach symulacji wystąpiły wolne klatki. Sześć testów skryptu pomiarowego na danych syntetycznych zaliczono oddzielnie od testów aplikacji. Brakuje pomiarów sprzętowych. Wartości z komputera nie pozwalają wyliczyć płynności telefonu.

## Powtórzenie prób

```sh
./gradlew clean assembleDebug testDebugUnitTest lintDebug
qa/timer-restart.sh
qa/widget-restart.sh
python -B -m unittest discover -s qa -p 'test_metrics.py'
```

Dwa skrypty restartu wykonują po dwie oddzielne sesje Gradle. Raporty testów Gradle w tym samym katalogu są zastępowane przy następnym przebiegu. Użyto JDK 21, narzędzi Android SDK 36.0.0, platformy 37.0 i Robolectric 4.18.1. W trybie offline potrzebna jest lokalna pamięć zależności.

---

# Raport prób Luma 0.4.0 (4)

Kompilacja testowa na Androida 12 lub nowszego, docelowy Android 17. Ocena dotyczy 49-stronicowego planu v2 oraz prób lokalnych. Odbiór na Galaxy S26 Ultra, porównanie obrazu i ruchu z iPhone’em oraz pomiary wydajności nadal wymagają sprzętu.

## Wynik

W wersji testowej można sprawdzić **31 z 42 zadań**. Cztery są w toku, a siedem serii prób wymaga sprzętu lub danych referencyjnych. [Pełna lista i ograniczenia](STAN.txt).

Zaliczono **87 testów** bez pominięć. Zestaw obejmuje 37 scenariuszy Compose, 10 testów szkła, 14 testów układu, 5 geometrii i zgodności zapisu, 8 powiadomień i multimediów, 4 hosta widżetów, 3 tapety, 3 dopasowania ikon oraz po jednym teście latarki, odzyskania pliku i odtworzenia widżetów. Dodatkowy przebieg T20 powtarza dwa z tych testów w oddzielnych procesach.

Próby interfejsu wykonano w Robolectric 4.18.1 z Androidem 17 i grafiką natywną. Osobny test rysowania używa Androida 12 (API 31). Użyto JDK 21, Gradle 9.3.1, AGP 9.1.1 i SDK 37.0. Główny ekran testowy ma 412 × 915 dp (824 × 1830 px). Próby małych ekranów obejmują 320 × 720 i 320 × 640 dp. Testy korzystają z demonstracyjnego katalogu, lokalnych alertów i symulowanych sesji muzyki. Zapisano 58 zrzutów.

```sh
qa/widget-restart.sh --offline
./gradlew --offline clean assembleDebug testDebugUnitTest lintDebug
```

Dostęp do sieci jest potrzebny przy pierwszym pobieraniu zależności. W opisanym przebiegu korzystano z pamięci lokalnej. Lint nie zgłosił błędów ani ostrzeżeń w tym trybie. Kontrola dostępności nowszych wersji zależności wymaga połączenia z siecią.

Po pełnym przebiegu zastąpiono ręczne przesuwanie płótna podglądu przez `Canvas.withTranslation`. Powtórzono 12 testów optyki i ustawień, budowę APK oraz Lint. Dla każdej z trzech prób podglądu po pominięciu górnych 410 px z zegarem uzyskano 0 różnic na 1 170 080 pikselach.

**Płynność wymaga weryfikacji na sprzęcie.** W powtórce z Robolectric log HWUI zgłosił siedem wolnych klatek w zakresie 708–950 ms. W tym samym czasie działał Lint. Z tych danych nie da się ustalić czasu klatek na telefonie. W T34 trzeba porównać ten sam gest z pełnym efektem i z opcją „Proste szkło” na fizycznym Galaxy.

Testowy APK ma identyfikator `pl.hibanax.luma` i kod wersji 4. Sprawdzono podpis v2, wyrównanie do stron 16 KB i zgodność certyfikatu z wydaniami 0.1.0, 0.2.0 i 0.3.0 przygotowanymi w tym środowisku. Własne kompilacje mogą mieć inny certyfikat. Klucz prywatny pozostaje poza projektem. Instalacja aktualizacji na telefonie wymaga osobnego sprawdzenia.

## Wyniki zmian w 0.4.0

- **T13, T15 i R16** obejmują kontrast na jasnym i ciemnym tle, rozdzielenie kanałów barwnych przy brzegu, łączenie soczewek, ugięcie linii na szachownicy i powrót refleksu po anulowaniu dotyku. Test sprawdził również przeciąganie od krawędzi paska wyboru w obie strony, granicę suwaka, zmianę przełącznika, anulowanie, reset i odtworzenie ustawień. [Kod, wzorce i ograniczenia prób](SZKLO.md).
- **T08, M01 i M08** obejmują cofnięcie gestu, podgląd strony, anulowanie, ukryte strony profilu oraz wywołanie Home podczas podglądu. Ta sama instancja aktywności wraca do zapisanego układu. Następne przesunięcie działa. Ruch systemowego okna na One UI pozostaje do sprawdzenia.
- **T20** obejmuje szybkie przewinięcia na zegarze, kalendarzu i baterii, zmianę rozmiaru kalendarza na 4 × 4 i odtworzenie układu. Skrypt [widget-restart.sh](widget-restart.sh) przenosi plik zapisu między dwoma procesami testowymi i sprawdza ich różne identyfikatory. Drugi proces tworzy HomeActivity, porównuje cały układ i sprawdza, czy nie nastąpiło przypadkowe uruchomienie. Oba procesy działają w Robolectric. Sterowanie zewnętrznymi widżetami wymaga telefonu.
- **R01, R33–R36** obejmują proporcje siatki, dopasowanie wyspy do centralnego i przesuniętego otworu, układ przy szerokim wycięciu oraz bezpieczne miejsce na przyciski. Geometrię obliczano dla czterech rozmiarów ekranu, czterech wysokości górnego paska, trzech dolnych marginesów i dwóch rozmiarów ikon. Na telefonie trzeba zmierzyć obszar ikon systemu i wycięcie.
- **R23 i R26** obejmują pomiar położenia łączności, muzyki oraz małego i dużego suwaka na ekranie 412 × 915 dp. Test dopuszcza 0,8 punktu procentowego różnicy względem każdej współrzędnej z planu. Sprawdzono też regulację dotknięciem i przeciągnięciem bez zmiany grupy.
- **R43–R45** obejmują tło bez ikon, odsłanianie opcji, cofnięcie gestu oraz podmianę wiadomości w trakcie przesunięcia. Stare akcje nie usuwają ani nie ukrywają nowego wpisu o tym samym kluczu. Wpis stały ma wyłącznie akcję lokalną.
- **T35, T38 i T39** obejmują ustawienia ruchu i przezroczystości, przyciski w rogach, akcje dostępności stron i stosów, kontrast podpisów oraz zmianę gęstości źródłowej bitmapy z 160 do 640 dpi. Przetestowano odczyt układu bez nowych pól. Odczyt głosowy TalkBack, gesty na krawędziach Samsunga i wydajność GPU pozostają otwarte.

Porównanie z wersją sprzed włączenia soczewek objęło po 15 nieruchomych ikon w domyślnym stylu na czterech tapetach. W środkowych obszarach 124 × 124 px tych ikon nie zmienił się żaden piksel. Wyłączono zegar z ruchomymi wskazówkami. Tło docka zmieniło się na każdym z czterech obrazów. To kontrola zachowania kolorowych ikon Lumy.

## Wcześniejsze funkcje objęte testami

- **Home i katalog**. Sprawdzono odmowę i utratę roli, zachowanie dostępu do ustawień, wybór użytkownika i komponentu oraz zniknięcie wpisów po blokadzie profilu służbowego. Test przechwycił wywołania interfejsu LauncherApps. Symulowana aktualizacja zmieniła nazwę i ikonę, a wyłączenie, zawieszenie, usunięcie i ponowna instalacja zachowały pozycję skrótu.
- **Widżety i kopia**. Sprawdzono wybór, odrzucenie obcego identyfikatora, anulowanie zgody i konfiguracji, zmianę dostawcy oraz ponowne powiązanie w tym samym polu. W przypadku zbyt dużego zapisu aplikacja zachowała poprzedni układ i powiązania. Kopia zachowuje foldery, stosy, profile i wybór ikon. Nie przenosi historii, bieżącego odliczania, zgód, zdjęć ani identyfikatorów widżetów.
- **Narzędzia i tapety**. Scenariusze objęły cztery skróty łączności, głośność z niezerowym minimum, podłączenie i odłączenie słuchawek, jasność okna, przywrócenie jasności systemowej i latarkę. Symulacja częściowego błędu zapisu tapet potwierdziła kolejność pulpitu, blokady i ponowienia wyłącznie blokady. Sprawdzono brak zdjęcia i odmowę systemu.
- **Powiadomienia**. Testy liczby, stosów i listy przy 0, 1 i 3 wpisach, prywatności, przestarzałej akcji, ukrycia lokalnego, wpisu stałego, grupowania i cofnięcia dostępu. Zawartość alertów nie trafia do pliku układu.
- **Kapsuła**. Dwa odtwarzacze, brak okładki i pozycji, opcjonalne akcje, wybór źródła, zakończenie sesji, jednoczesny minutnik, pauza, przedłużenie, przywrócenie aktywności, przypinanie i zwijanie w górę. Nakładka znika po obrocie do poziomu, blokadzie, cofnięciu zgody, długim dotknięciu i powrocie na pulpit w symulacji.
- **Kontrola wcześniejszych funkcji**. Zestaw 32 kombinacji wyglądu obejmuje 2 wielkości ikon, 4 style i 4 tapety. W każdej próbie sprawdzono 20 ikon i dwa liczniki. Wśród 26 testowych wpisów 17 miało warstwę monochromatyczną, a 9 wymagało zamiennika. [Dane testowe](ikony-testowe.tsv). Wynik dla zainstalowanych aplikacji pokaże „Raport ikon”. Pozostałe próby objęły m.in. skalę tekstu 130%, 250 zmian położenia elementów oraz odzyskanie poprzedniej kopii.

## Zakres planu

| Zadania | Zrealizowane w tej wersji | Ograniczenia i kolejne próby |
|---|---|---|
| T01, T02, T03, T38 | Przyjęto polski układ pionowy i proporcje z PDF. Powiadomienia i narzędzia zaczynają się poniżej paska, wyspa dostosowuje położenie do wycięcia. | Brak fizycznego iPhone’a 17 Pro i Galaxy S26 Ultra. Potrzebne oryginalne kadry i pomiary krawędzi One UI. |
| T04, T37 | Skrypt porównuje obrazy względem szerokości, kotwicy i masek. Font Inter OFL zawiera polskie litery i cyfry o równych szerokościach. | Kontrola tożsamości po zamaskowaniu 110 px u góry dała 0 różnic na 1 417 280 pikselach. Nie jest to pomiar podobieństwa do iOS. |
| T05–T08, T40 | Podgląd, prośba o rolę Home, powrót do ustawień, katalog według profilu i komponentu, inicjalizacja pulpitu, przewijanie, dock, biblioteka. | Interakcje z rolą i profilami sprawdzono w Robolectric. Faktyczny start obcych aplikacji, restart telefonu i zachowanie na One UI wymagają urządzenia. Aplikacja nie żąda dostępu do profilu prywatnego. |
| T09–T12 | Edycja, foldery 3 × 3, ukrywanie i zmiana kolejności stron, lokalne wyszukiwanie, 250 operacji z kontrolą ponownego odczytu. Odtworzenie kopii po przerwanym zapisie i uszkodzeniu pliku. | Nową stronę można dodać w edytorze lub z menu skrótu. Przy brzegu przewijają się istniejące strony. Automatyczny test obejmuje utworzenie i otwarcie folderu, 10 skrótów zbadano w modelu. |
| T13–T16, T39, T41 | Tło własne i lokalne zdjęcia, soczewka z dwiema próbkami tła, kontrast, kolor, pipeta, tryby ikon. 32 kombinacje zrzutów. | Dla każdej próby sprawdzono szerokość 20 ikon, brak przecięć, obecność etykiet i tożsamość zapisanych pozycji. Do sprawdzenia czytelność rzeczywistych symboli i odznak oraz działanie TalkBack w One UI. Pełny shader i uproszczona ścieżka programowa mogą różnić się przy krawędziach. Obie wymagają próby na sprzęcie. |
| T17–T20 | Zegar, bateria, zdjęcia, kalendarz z samymi datami, strony, stosy, Dzisiaj i host Androida. Zapis po zmianie rozmiaru odtworzono w drugim procesie testowym. | Testy hosta z symulowanym dostawcą przeszły. Potrzebne testy konfiguracji, zmiany rozmiarów i zwalniania identyfikatorów u rzeczywistych dostawców. Stosy obsługują zgodne karty własne. Brak odczytu wydarzeń kalendarza. |
| T21–T24 | Dwie domyślne grupy kontrolek, edycja, głośność, jasność lokalna, latarka, ustawienia łączności i lokalne profile czasowe. | Narzędzia sieciowe są skrótami do Androida. Do sprawdzenia automat jasności, słuchawki, aparat i nawigacja przyciskami. Profile mają czas zakończenia, bez cyklicznego harmonogramu. |
| T25–T28 | Filtr źródeł, ukryta treść, liczba, stosy i lista alertów, odznaki, sesje multimediów, minutnik, lokalna kapsuła oraz opcja nakładki. | Testy cofnięcia zgody i utraty połączenia przeszły w symulacji. Brak prób z rzeczywistymi dostawcami. Nakładka pokazuje skrót do minutnika lub muzyki, bez pełnego panelu sterowania. Nawigacja i połączenia mogą przekazać dostępną akcję z alertu. |
| T29–T32 | Podgląd dwóch kadrów i zegara, skalowanie, zdjęcie systemowe po osobnym poleceniu, wynik osobno dla każdego celu. | Bez segmentacji pierwszego planu. Ostateczny ekran blokady, uwierzytelnianie, ostatnie aplikacje i PiP pozostają funkcjami One UI. Zapis tapet wymaga próby na telefonie. |
| T33–T36 | Pakiet podpisany testowo, instrukcja powrotu, zrzuty, odtwarzalne testy i skrypt porównawczy. | Bez pomiarów ruchu, energii, temperatury, p95 i fizycznego TalkBack. Decyzja o publikacji pozostaje otwarta. |
| T42 | Import z potwierdzeniem i eksport układu, walidacja formatu, rodziców i kolizji. Testy kopii bez identyfikatorów obcych widżetów. | Systemowy wybór pliku sprawdzono na symulowanym dostawcy. Pozostaje próba i ponowne wiązanie na drugim telefonie. Kopia nie przenosi zdjęć, zgód, historii ani aktywnych odliczań. |

## Kontrola na telefonie

1. **X01–X07**. Zacznij w podglądzie, odrzuć rolę Home, potem nadaj ją i wróć do One UI. Zablokuj profil służbowy, odinstaluj aplikację testową, usuń lokalny skrót i sprawdź bibliotekę.
2. **X08–X16**. Spróbuj przepełnić dock. Cofnij gest między stronami. Przenieś i rozpakuj folder. Sprawdź „Łódź”, pustą frazę i brak wyniku. Anuluj edycję szkła. Dwukrotnie przerwij wiązanie widżetu i sprawdź odzyskanie po restarcie.
3. **X17–X24**. Wróć z ustawień łączności. Zmień wyjście audio, zakończ profil, odmów dostępu do alertów. Na danych testowych sprawdź usuwanie i grupowanie, odwołaj obie zgody specjalne, sprawdź PiP i częściowy zapis pary tapet.
4. **M01–M08**. Nagraj po pięć przejść w obie strony dla stron, skrótu, folderu, wyszukiwania, narzędzi, kapsuły, powiadomień oraz startu aplikacji i powrotu. Powtórz z gestami i przyciskami systemowymi. Dla każdej próby zanotuj wersję systemu, model, skalę, częstotliwość odświeżania, pliki, odchylenia i wynik.
5. Oddzielnie sprawdź Spotify, YouTube Music, trasę, wiadomości, rozmowę, ładowanie i słuchawki. Bez uprawnień lub po zakończeniu sesji dane nie mogą pozostawać widoczne. Przetestuj duże litery, TalkBack, ograniczenie ruchu oraz przezroczystości.
6. Zmierz czasy klatek na sprzęcie w wariantach bez szkła, ze szkłem i z nakładką. Cel z planu to p95 `frameOverrunMs ≤ 0`. Sprawdź także temperaturę i zużycie w spoczynku. Nie wydawaj wersji produkcyjnej przy utracie układu, ujawnianiu prywatnych danych lub problemach z powrotem do One UI.

## Porównanie PNG

Wymagane są Python 3, Pillow i NumPy. Obrazy powinny przedstawiać ten sam układ i nie mieć ramki urządzenia. Prostokąty maski są podawane w pikselach obrazu referencyjnego, kolejno lewo, góra, szerokość i wysokość. Parametr można powtarzać.

```sh
python qa/compare.py wzorzec.png galaxy.png --anchor top --mask 0 0 824 110
python qa/compare.py wzorzec.png galaxy.png --anchor bottom
```

Skrypt podaje liczbę zmienionych pikseli i różnice kanałów RGB we wspólnym obszarze. Progi geometrii oraz przebieg animacji należy ocenić osobno według s. 43 planu.
