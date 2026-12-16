# Raport prób Luma 0.2.0 (2)

**Wynik** • Kompilacja testowa do weryfikacji na telefonie. Nie przeprowadzono odbioru na urządzeniach. Punktem odniesienia był 49-stronicowy plan v2 dostarczony w PDF. Nie było osobnego atlasu, nagrań z czasami klatek ani zrzutów z urządzeń.

## Co sprawdzono

- `./gradlew assembleDebug testDebugUnitTest lintDebug` zakończyło się powodzeniem. JDK 21, Gradle 9.3.1, AGP 9.1.1, Android SDK 37.0. Min SDK 31, target SDK 37. Lint zgłosił 0 błędów, 28 ostrzeżeń (22 propozycje użycia KTX i 6 o wersjach zależności lub narzędzi) oraz 1 podpowiedź dotyczącą stanu liczbowego.
- **30 testów przeszło**, 0 pominiętych. 11 testów układu, 3 testy dopasowania ikon i zgodności zapisu, 1 test odzyskiwania pliku oraz 15 scenariuszy interfejsu. Android 17 API 37 w Robolectric 4.18.1, grafika natywna, 412 × 915 dp, 824 × 1830 px, 26 testowych wpisów LauncherApps. Zrzuty przedstawiają zawartość okna w teście. Brakuje fizycznego wycięcia, klawiatury Samsunga i pasków One UI.
- `apksigner verify` potwierdził podpis v2 kluczem debug. `zipalign -c -P 16 4` zakończyło się powodzeniem. Manifest nie żąda internetu, pełnego dostępu do plików, listy wszystkich pakietów ani usługi dostępności.
- Plik kompilacji powstał w środowisku testowym. Własna kompilacja może mieć inny skrót i certyfikat. Klucz prywatny nie jest publikowany.

## Zmiany od wersji 0.1.0

- **21 z 42 zadań** ma sprawdzalny rezultat w wersji testowej. Do tej grupy dołączyły T14, T15, T16, T19, T22 i T41. 14 wymaga dalszej pracy, w tym testów integracji. 7 serii pomiarów i prób czeka na rozpoczęcie. [Pełna lista z uzasadnieniami](STAN.txt).
- **T14, T15, T16 i T41**. 24 pełnokolorowe wzory, 60 dokładnie dopasowanych identyfikatorów i opcjonalny wybór dla pojedynczej aplikacji. Testy zweryfikowały wczytanie starego formatu ustawień, zapis i anulowanie wyboru, pipetę, odtworzenie koloru po ponownym utworzeniu aktywności, przełączanie na ikony Androida i obecność nazw przy skali tekstu 130%. Regulator krycia sprawdzono przy 0%, 50%, 100% i po odtworzeniu zapisanego 72%.
- **T16 i T41**. W każdej z 24 kombinacji sprawdzono szerokość i brak przecięć 20 ikon, podpisy, nazwy dostępności, trwałość ustawień oraz położenie odznak „3” i „99+”. Dla 26 wpisów potwierdzono obecność przezroczystych i widocznych pikseli maski. [Wykaz testowych warstw monochromatycznych](ikony-testowe.tsv) zawiera 17 warstw udostępnionych i 9 zamienników, w tym dwa przypadki starszego formatu. To właściwości danych testowych. Na telefonie widok **Raport ikon** pokaże faktyczny wynik dla zainstalowanych wersji aplikacji.
- **T19 i T22**. Próby objęły zmianę kolejności, wyjęcie widżetu, zachowanie wybranej karty i zdjęcia, anulowanie, edycję osobno na pulpicie i w Dzisiaj. Przeciągnięcie, zmianę rozmiaru i grupy kontrolki potwierdzono po ponownym otwarciu narzędzi i odczycie pliku.
- **T08, T20 i T42**. Testy wykryły błąd indeksu po dodaniu strony. Po powiązaniu liczby i zawartości stron z tą samą listą testy powiększenia kalendarza do 4 × 4 i importu układu przeszły. Sprawdzono także cofnięcie gestu, żądanie powrotu do Home, szybkie przesunięcia na trzech rodzajach widżetów i anulowanie importu. Wybór dokumentu był symulowany. Aktywność utworzono ponownie w tym samym procesie.

## Zakres planu

| Zadania | Zrealizowane w tej wersji | Ograniczenia i kolejne próby |
|---|---|---|
| T01, T02, T03, T38 | Przyjęto polski układ pionowy i proporcje z PDF. Panele zaczynają się poniżej paska. | Brak fizycznego iPhone’a 17 Pro i Galaxy S26 Ultra. Potrzebne oryginalne kadry i pomiary krawędzi One UI. |
| T04, T37 | Skrypt porównuje obrazy względem szerokości, kotwicy i masek. Font Roboto OFL zawiera polskie litery i cyfry o równych szerokościach. | Kontrola tożsamości po zamaskowaniu 110 px u góry dała 0 różnic na 1 417 280 pikselach. Nie jest to pomiar podobieństwa do iOS. |
| T05–T08, T40 | Podgląd, prośba o rolę Home, powrót do ustawień, katalog według profilu i komponentu, inicjalizacja pulpitu, przewijanie, dock, biblioteka. | Próby roli, startu prawdziwych aplikacji, restartu telefonu i profili służbowych wymagają urządzenia. Aplikacja nie żąda dostępu do profilu prywatnego. |
| T09–T12 | Edycja, foldery 3 × 3, ukrywanie i zmiana kolejności stron, lokalne wyszukiwanie, 250 operacji z kontrolą ponownego odczytu. Odtworzenie kopii po przerwanym zapisie i uszkodzeniu pliku. | Nową stronę można dodać w edytorze lub z menu skrótu. Przy brzegu przewijają się istniejące strony. Automatyczny test obejmuje utworzenie i otwarcie folderu, 10 skrótów zbadano w modelu. |
| T13–T16, T39, T41 | Tło własne i lokalne zdjęcia, szkło z pomniejszonej próbki tła, kontrast, kolor, pipeta, tryby ikon. 24 kombinacje zrzutów. | Dla każdej próby sprawdzono szerokość 20 ikon, brak przecięć, obecność etykiet i tożsamość zapisanych pozycji. Do sprawdzenia czytelność rzeczywistych symboli i odznak oraz działanie TalkBack w One UI. Brak optycznej symulacji refrakcji. |
| T17–T20 | Zegar, bateria, zdjęcia, kalendarz z samymi datami, strony, stosy, Dzisiaj i host Androida. Odczyt indeksu stosu po restarcie sprawdzono w modelu. | Potrzebne testy przydzielania, anulowania, konfiguracji i zmiany rozmiarów u rzeczywistych dostawców. Stosy obsługują zgodne karty własne. Brak odczytu wydarzeń kalendarza. |
| T21–T24 | Dwie domyślne grupy kontrolek, edycja, głośność, jasność lokalna, latarka, ustawienia łączności i lokalne profile czasowe. | Narzędzia sieciowe są skrótami do Androida. Do sprawdzenia automat jasności, słuchawki, aparat i nawigacja przyciskami. Profile mają czas zakończenia, bez cyklicznego harmonogramu. |
| T25–T28 | Filtr źródeł, ukryta treść, liczba, stosy i lista alertów, odznaki, sesje multimediów, minutnik, lokalna kapsuła oraz opcja nakładki. | Test pominięcia dostępu do alertów przeszedł. Brak prób z prawdziwymi dostawcami i przy cofnięciu zgód. Nakładka pokazuje skrót do minutnika lub muzyki, bez pełnego panelu sterowania. Nawigacja i połączenia mogą przekazać dostępną akcję z alertu. |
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
