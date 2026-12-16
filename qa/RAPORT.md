# Raport prób Luma 0.3.0 (3)

Kompilacja testowa na Androida 12 lub nowszego, docelowy Android 17. Ocena dotyczy 49-stronicowego planu v2 oraz prób lokalnych. Odbiór na Galaxy S26 Ultra, porównanie obrazu i ruchu z iPhone’em oraz pomiary wydajności nadal wymagają sprzętu.

## Wynik

- **29 z 42 zadań** ma sprawdzalny rezultat w tej wersji, 6 jest w toku, 7 serii prób czeka na rozpoczęcie. Do grupy wykonanej lokalnie doszły T05, T06, T18, T21, T25, T26, T31 i T42. [Pełna lista i ograniczenia](STAN.txt).
- **56 testów przeszło**. Nie pominięto żadnego. 26 scenariuszy interfejsu, 14 testów układu, 7 powiadomień i multimediów, 4 hosta widżetów, 3 dopasowania ikon, 1 latarki i 1 odzyskania pliku. Zrzuty przedstawiają testowy katalog aplikacji, sesje i powiadomienia z danymi demonstracyjnymi. W APK użytkownik zobaczy własne aplikacje.
- **Środowisko**. JDK 21, Gradle 9.3.1, AGP 9.1.1, Android SDK 37.0, Robolectric 4.18.1, grafika natywna. Ekran testowy 412 × 915 dp (824 × 1830 px) oraz próba kapsuły przy 320 × 720 dp. Po zmianach wyglądu `assembleDebug`, `testDebugUnitTest` i `lintDebug` uruchomiono z dostępem do sieci, z lustrem Maven Central. Lint: 0 błędów i 6 ostrzeżeń, wszystkie o nowszych wersjach Gradle i bibliotek, bez uwag do kodu.
- **Pakiet**. APK przeszedł weryfikację podpisu v2 i wyrównania plików do stron 16 KB. Ten sam certyfikat testowy co w 0.1.0 i 0.2.0, identyfikator `pl.hibanax.luma`, kod wersji 3. Instalacja aktualizacji na telefonie pozostaje do sprawdzenia. Własne kompilacje mogą mieć inny certyfikat. Klucz prywatny pozostaje poza archiwum.

## Wygląd według ramek planu

- **Pulpit i R01**. Zrzut `screens/home.png` nałożono na ramkę R01 (s. 4–5) w 10 prostokątach: wyspa, dwa widżety, cztery rzędy ikon, Szukaj, dock i pierwsza ikona docka. Po zmianie wszystkie elementy mieszczą się w ramkach. Wcześniej rzędy miały skok 12,65% wysokości zamiast 11,6%, a siatka zaczynała się za nisko. Test `desktopRhythmFollowsR01` pilnuje proporcji: siatka od 9,3%, rząd 11,6%, Szukaj od 80,1%, dock od 85,8% i wysokość 12,8%, ikona 16,4% szerokości.
- **Górny pasek**. Wyspa leży na kamerze w wierszu paska stanu. Dzwonek i zębatka zniknęły z pulpitu, ich miejsce zajmują niewidoczne pola z nazwami dla TalkBack. Gesty w dół spod paska działają jak wcześniej.
- **Wygląd**. Domyślna tapeta Perła ma neutralne, srebrno-beżowe barwy podobne do R01. Font Inter zastąpił Roboto, podpisy mają zwykłą grubość i słabszy cień.
- **Panele**. Narzędzia bez tytułu i z jaśniejszym tłem (R23), duży suwak jasności i głośności (R26), powiadomienia z datą, zegarem i kartami na dole (R43), rozwinięta wyspa jako czarny panel od kamery (R36).
- **Ograniczenie zrzutów**. Robolectric nie rysuje rozmycia, więc w zrzutach paneli pulpit jest ostry. Na telefonie z Androidem 12 lub nowszym tło jest rozmyte.

## Zmiany od wersji 0.2.0

- **Home i katalog**. Sprawdzono odmowę i utratę roli, zachowanie dostępu do ustawień, wybór użytkownika i komponentu oraz zniknięcie wpisów po blokadzie profilu służbowego. Test przechwycił wywołania interfejsu LauncherApps. Symulowana aktualizacja zmieniła nazwę i ikonę, a wyłączenie, zawieszenie, usunięcie i ponowna instalacja zachowały pozycję skrótu.
- **Widżety i kopia**. Sprawdzono wybór, odrzucenie obcego identyfikatora, anulowanie zgody i konfiguracji, zmianę dostawcy oraz ponowne powiązanie w tym samym polu. W przypadku zbyt dużego zapisu aplikacja zachowała poprzedni układ i powiązania. Kopia zachowuje foldery, stosy, profile i wybór ikon. Nie przenosi historii, bieżącego odliczania, zgód, zdjęć ani identyfikatorów widżetów.
- **Narzędzia i tapety**. Scenariusze objęły cztery skróty łączności, głośność z niezerowym minimum, podłączenie i odłączenie słuchawek, jasność okna, przywrócenie jasności systemowej i latarkę. Symulacja częściowego błędu zapisu tapet potwierdziła kolejność pulpitu, blokady i ponowienia wyłącznie blokady. Sprawdzono brak zdjęcia i odmowę systemu.
- **Powiadomienia**. Testy liczby, stosów i listy przy 0, 1 i 3 wpisach, prywatności, przestarzałej akcji, ukrycia lokalnego, wpisu stałego, grupowania i cofnięcia dostępu. Zawartość alertów nie trafia do pliku układu.
- **Kapsuła**. Dwa odtwarzacze, brak okładki i pozycji, opcjonalne akcje, wybór źródła, zakończenie sesji, jednoczesny minutnik, pauza, przedłużenie, przywrócenie aktywności, przypinanie i zwijanie w górę. Nakładka znika po obrocie do poziomu, blokadzie, cofnięciu zgody, długim dotknięciu i powrocie na pulpit w symulacji.
- **Kontrola wcześniejszych funkcji**. Zestaw 32 kombinacji wyglądu obejmuje 2 wielkości ikon, 4 style i 4 tapety. W każdej próbie sprawdzono 20 ikon i dwa liczniki. Wśród 26 testowych wpisów 17 miało warstwę monochromatyczną, a 9 wymagało zamiennika. [Dane testowe](ikony-testowe.tsv). Wynik dla zainstalowanych aplikacji pokaże „Raport ikon”. Pozostałe próby objęły m.in. skalę tekstu 130%, 250 zmian położenia elementów oraz odzyskanie poprzedniej kopii.

## Zakres planu

| Zadania | Zrealizowane w tej wersji | Ograniczenia i kolejne próby |
|---|---|---|
| T01, T02, T03, T38 | Przyjęto polski układ pionowy i proporcje z PDF. Powiadomienia i narzędzia zaczynają się poniżej paska, rozwinięta wyspa na wysokości kamery. | Brak fizycznego iPhone’a 17 Pro i Galaxy S26 Ultra. Potrzebne oryginalne kadry i pomiary krawędzi One UI. |
| T04, T37 | Skrypt porównuje obrazy względem szerokości, kotwicy i masek. Font Inter OFL zawiera polskie litery i cyfry o równych szerokościach. | Kontrola tożsamości po zamaskowaniu 110 px u góry dała 0 różnic na 1 417 280 pikselach. Nie jest to pomiar podobieństwa do iOS. |
| T05–T08, T40 | Podgląd, prośba o rolę Home, powrót do ustawień, katalog według profilu i komponentu, inicjalizacja pulpitu, przewijanie, dock, biblioteka. | Interakcje z rolą i profilami sprawdzono w Robolectric. Faktyczny start obcych aplikacji, restart telefonu i zachowanie na One UI wymagają urządzenia. Aplikacja nie żąda dostępu do profilu prywatnego. |
| T09–T12 | Edycja, foldery 3 × 3, ukrywanie i zmiana kolejności stron, lokalne wyszukiwanie, 250 operacji z kontrolą ponownego odczytu. Odtworzenie kopii po przerwanym zapisie i uszkodzeniu pliku. | Nową stronę można dodać w edytorze lub z menu skrótu. Przy brzegu przewijają się istniejące strony. Automatyczny test obejmuje utworzenie i otwarcie folderu, 10 skrótów zbadano w modelu. |
| T13–T16, T39, T41 | Tło własne i lokalne zdjęcia, szkło z pomniejszonej próbki tła, kontrast, kolor, pipeta, tryby ikon. 32 kombinacje zrzutów. | Dla każdej próby sprawdzono szerokość 20 ikon, brak przecięć, obecność etykiet i tożsamość zapisanych pozycji. Do sprawdzenia czytelność rzeczywistych symboli i odznak oraz działanie TalkBack w One UI. Brak optycznej symulacji refrakcji. |
| T17–T20 | Zegar, bateria, zdjęcia, kalendarz z samymi datami, strony, stosy, Dzisiaj i host Androida. Odczyt indeksu stosu po restarcie sprawdzono w modelu. | Testy hosta z symulowanym dostawcą przeszły. Potrzebne testy konfiguracji, zmiany rozmiarów i zwalniania identyfikatorów u rzeczywistych dostawców. Stosy obsługują zgodne karty własne. Brak odczytu wydarzeń kalendarza. |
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
