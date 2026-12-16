# T34. Próba na urządzeniu

[metrics.py](metrics.py) działa na komputerze z Pythonem 3.10+ i ADB. Wymaga telefonu z Lumą i włączonym debugowaniem na zaufanym komputerze. Skrypt odczytuje dane systemowe, pozostawia ustawienia i liczniki telefonu bez zmian. Zapisuje raport JSON na standardowe wyjście. W repozytorium są testy z danymi syntetycznymi. Brak wyników z fizycznego Galaxy.

## Porównywalne warunki

1. Ustal tę samą tapetę, układ i zestaw danych. Zanotuj odświeżanie ekranu, jasność, ustawienie oszczędzania energii, wersję systemu i temperaturę otoczenia. Przy każdej próbie użyj tej samej wersji aplikacji. Jeśli jest kilka telefonów, podaj identyfikator przez `--serial`.
2. Wybierz ustawienia ręcznie według tabeli. Argumenty skryptu opisują przygotowaną próbę. Skrypt nie odczytuje ustawień profilu ani nie włącza uprawnień.
3. Zacznij od pulpitu. W próbie interaktywnej wykonaj co najmniej pięć takich samych cykli. Przesuń stronę i wróć, otwórz i zamknij narzędzia, rozwiń i zwiń wyspę. Do porównań zachowaj tę samą kolejność i czas gestów.
4. Oddziel próbę po starcie od próby po rozgrzaniu telefonu. Tryb `cold` oznacza pierwszą serię po starcie. Skrypt mierzy klatki po uruchomieniu pomiaru, bez czasu startu aplikacji.

| Wariant | Ustawienia w Lumie |
|---|---|
| `solid` | Włącz „Ogranicz przezroczystość”. Wyłącz kapsułę nad aplikacjami. |
| `simple` | Wyłącz ograniczenie przezroczystości. Włącz „Proste szkło”. Pozostaw kapsułę nad aplikacjami wyłączoną. |
| `glass` | Wyłącz obie powyższe opcje. Pozostaw kapsułę nad aplikacjami wyłączoną. |
| `island` | Ustaw pełne szkło. Włącz kapsułę nad aplikacjami i uruchom minutnik. Przejdź do tej samej aplikacji testowej, sprawdź obecność wyspy i wróć. Porównaj z identycznym przejściem w wariancie `glass`. |

```sh
python qa/metrics.py --mode solid --phase cold --seconds 60 > solid-cold.json
python qa/metrics.py --mode glass --phase warm --seconds 60 > glass-warm.json
python qa/metrics.py --mode island --phase idle --seconds 600 > island-idle.json
```

Dla każdego wariantu powtórz wszystkie trzy fazy. Jeśli ADB nie ma w PATH, użyj `--adb /ścieżka/do/adb`. Pomiar nie obejmuje danych innych aplikacji. Plik zawiera model urządzenia, wersję Androida, wersję Lumy, godzinę UTC, parametry próby, czasy i dane baterii. Z raportu pominięto numer seryjny, identyfikatory okien i pełne zrzuty systemowe.

## Jak odczytać wynik

- **Klatki** pochodzą z kolejnych odczytów `dumpsys gfxinfo pl.hibanax.luma framestats`. Skrypt pomija poprzednie klatki z pierwszego odczytu, powtórzone próbki, niepełne znaczniki czasu i wiersze z flagą różną od zera. Brak poprawnych nowych klatek kończy próbę komunikatem. Skrypt łączy klatki okien Lumy. Krótki bufor systemowy, przerwy w ADB i samo odpytywanie mogą wpłynąć na wynik.
- **p95_completed_minus_deadline_ms** to 95. percentyl różnic `FrameCompleted − FrameDeadline` w milisekundach, obliczony metodą najbliższej rangi. Wynik dodatni oznacza przekroczenie terminu. Ta miara pomaga znaleźć problemy. Cel z planu `p95 frameOverrunMs ≤ 0` wymaga osobnego potwierdzenia za pomocą FrameTimingMetric lub śladu Perfetto na urządzeniu.
- **Spoczynek** mierzy tylko początek i koniec próby. Użyj bezprzewodowego ADB bez ładowania. Zostaw telefon w takim samym stanie ekranu przez cały ustalony czas. Przy sprawdzaniu kosztu aktywnej wyspy ekran musi pozostać odblokowany. Nie porównuj tej serii ze zgaszonym ekranem.
- **Temperatura** dotyczy baterii. Pole `device_charge_used_mah` podaje zmianę ładunku całego urządzenia z systemowego licznika w µAh. Wynik obejmuje też pracę ekranu, innych aplikacji i połączenia ADB. Rozdzielczość licznika może ukryć niewielką zmianę. Przy ładowaniu na początku lub końcu, rosnącym liczniku albo braku danych pole zawiera `null`. Odrzuć próby przerwane ładowaniem. Porównuj serie o tym samym czasie trwania i podawaj wyniki osobno.

## Testy narzędzia bez urządzenia

```sh
python -B -m unittest discover -s qa -p 'test_metrics.py'
```
