# Jak działa szkło Lumy

W aplikacji otwórz **Ustawienia Luma → Wygląd i szkło**. Przytrzymaj okrąg na próbce i przeciągnij go w prawo. Dotknij tła, by zamiast pasów zobaczyć szachownicę. Ten wzór ułatwia sprawdzenie, gdzie zaczyna się zniekształcenie. Puszczenie palca przywraca środek. Pełny efekt jest włączony domyślnie.

## Co obserwowaliśmy w trzech projektach

| Projekt i analizowana wersja | Obserwacja | Jak wykorzystujemy ją w Lumie |
|---|---|---|
| [LiquidGlassKit, Metal i Swift](https://github.com/DnV1eX/LiquidGlassKit/tree/2eb41c5d0115d23179d7a3eb133cb07bac7bb7d8/Sources/LiquidGlassKit) | Światło biegnie wzdłuż wspólnego obrysu. Kształty zbliżają się, łączą i rozdzielają. Przyspieszenie porusza soczewką. | Odległość do brzegu i kierunek normalnej sterują ugięciem oraz odbiciem. Dwie objętości łączy ta sama wielomianowa gładka suma odległości co w LiquidGlassKit. Normalna, ugięcie i środek każdej kropli przechodzą płynnie przez mostek, więc przy zmianie segmentu i przesuwaniu próbki nie powstaje szew. Rozciągnięta pigułka zachowuje prosty brzeg. Przełącznik (tor 63 × 28 dp) i suwak mają białą gałkę 37 × 24 dp, która pod palcem puchnie do 58 × 38 dp i staje się przezroczysta. Widać przez nią tor, a światło ugina się w niej o połowę słabiej niż w panelu, jak przy współczynniku 1,11. Wybór segmentu spoczywa jako biała pigułka o kryciu 30%. Uniesiony staje się soczewką, która rozciąga się i spłaszcza zgodnie z przyspieszeniem z ostatnich 0,3 s. |
| [AndroidLiquidGlass, Compose](https://github.com/Kyant0/AndroidLiquidGlass/tree/28df770f7a7b4e5aec58b3a27e4e242c72739625/backdrop/src/commonMain/kotlin/com/kyant/backdrop) | Współrzędne materiału są powiązane z tłem. Uchwyt unosi się, staje się bardziej przejrzysty i wraca z tłumieniem. | Dwie tekstury jednej tapety, pozycja w oknie i osobne warstwy treści. Sprężyny sterują krawędziami, naciskiem i powrotem uchwytu. |
| [liquid-glass-react, filtry i ruch](https://github.com/rdev/liquid-glass-react/tree/ac48eab18d1f7f444ae30002d240cae29c863a21/src) | Kanały RGB rozchodzą się przy brzegu. Odblask i odkształcenie reagują na pozycję wskaźnika. | Rozdzielenie barw zależy od ugięcia. Obserwator dotyku i najechania zmienia kierunek światła, translację oraz rozciągnięcie w dwóch osiach. |

To własna implementacja na Androida. Żaden z trzech projektów nie jest zależnością, podmodułem ani źródłem dołączonych grafik. Aplikacja nie używa Metal, filtrów SVG, WebView ani przechwytywania okien. Wspólne zachowania zostały dopasowane do pulpitu. Wersje iOS i przeglądarkowa mają też własne interfejsy i tryby, których Luma nie odtwarza jeden do jednego.

## Droga od tapety do gotowej kontrolki

1. [Wallpaper.kt](../app/src/main/java/pl/hibanax/luma/Wallpaper.kt) przygotowuje kadr i jego rozmytą kopię. Materiał korzysta z tapety Lumy, koloru toru kontrolki albo lokalnego wzoru. Nie odczytuje pikseli innych aplikacji ani zawartości powiadomień. Pełnoekranowe panele zasłaniają siatkę ikon.
2. [GlassOptics.kt](../app/src/main/java/pl/hibanax/luma/GlassOptics.kt) definiuje własny shader AGSL dla przyspieszanego sprzętowo płótna od Androida 13. Z odległości do zaokrąglonego obrysu wyznacza nachylenie brzegu. Szacuje przesunięcie promienia między powietrzem a szkłem o współczynniku 1,48. Różne położenia próbek czerwonej i niebieskiej tworzą dyspersję. Przy zerowym załamaniu ten krok znika. Refleksy zależą od kąta, jasności tła i położenia palca.
3. [RasterGlass.kt](../app/src/main/java/pl/hibanax/luma/RasterGlass.kt) obsługuje Androida 12, płótno programowe i błąd kompilacji shadera. Działa na pomniejszonej próbce. Przechowuje ostatni wynik powierzchni. Ten wariant ma prostsze światło i mniej szczegółowe krawędzie. **Proste szkło** to osobne ustawienie rezygnujące z obu metod refrakcji.
4. [Glass.kt](../app/src/main/java/pl/hibanax/luma/Glass.kt) oddziela materiał od treści. Ruch nie przechwytuje gestów kontrolek. [GlassControls.kt](../app/src/main/java/pl/hibanax/luma/GlassControls.kt) obsługuje przełączniki, suwaki i wybór segmentów. [GlassPreview.kt](../app/src/main/java/pl/hibanax/luma/GlassPreview.kt) rysuje interaktywną próbkę. Wyłączenie ruchu pomija sprężyny. Jednolite tło ma pierwszeństwo przed przezroczystością.

## Próby

[GlassOpticsTest.kt](../app/src/test/java/pl/hibanax/luma/GlassOpticsTest.kt) kompiluje shader i rejestruje polecenia z teksturami na RenderNode w Robolectric. Testy pikseli wariantu programowego obejmują Androida 12 i 17. Zrzuty z testów Compose powstają na płótnie programowym. To oddzielne próby od sprawdzenia wyglądu na prawdziwym GPU. [GlassControlsTest.kt](../app/src/test/java/pl/hibanax/luma/GlassControlsTest.kt) sprawdza dwa przeciągnięcia przełącznika. Krótki ruch, który nie dociera do drugiego końca, przełącza po puszczeniu palca. Ruch do końca i z powrotem zostawia poprzedni stan.

Opcjonalny [skrypt kontrolny](glass.py) wczytuje tekst shadera bezpośrednio z pliku Kotlin i uruchamia go w Skia na komputerze. Wymaga Pythona 3.12, NumPy i skia-python 144.1. Zapis filmu dodatkowo wymaga FFmpeg z libx264. Narzędzia te nie wchodzą do APK.

    python qa/glass.py
    python qa/glass.py --video szklo.mp4

W symulacji Skia na szachownicy włączenie dyspersji zmieniło 28 084 piksele przy krawędziach i 0 w badanych środkach. Po wyzerowaniu załamania zniknęły różnice. Film pokazuje ruch zadany w skrypcie. Nie jest nagraniem z telefonu ani testem płynności.

Na urządzeniu porównaj ten sam kadr przy kryciu 0%, 50% i 100%. Przesuwaj soczewkę po wzorze, zmieniaj jasność i szybko przełączaj segmenty. Następnie powtórz z prostym szkłem oraz z ograniczonym ruchem i przezroczystością. Trzeba jeszcze sprawdzić zachowanie pod palcem, czytelność, czas klatek, temperaturę i zużycie energii na Galaxy S26 Ultra.
