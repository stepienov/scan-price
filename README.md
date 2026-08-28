# Skaner cen

Aplikacja Android: otwierasz ją i od razu masz **tylny aparat**. Przykładasz go do etykiety z ceną w euro — po rozpoznaniu pojawia się dialog z nazwą, gramaturą, **ceną oryginalną w EUR** (żeby sprawdzić, czy OCR nie pomylił np. 3 z 8) oraz **ceną w złotych**.

Krzyżyk zamyka dialog, aparat zostaje włączony i możesz skanować kolejną metkę.

## Instalacja na telefonie

1. Pobierz plik [SkanerCen.apk](dist/SkanerCen.apk).
2. Na Androidzie zezwól na instalację z tej przeglądarki / z Plików (Ustawienia → Bezpieczeństwo → Instalowanie nieznanych aplikacji).
3. Otwórz pobrany APK i zainstaluj.
4. Przy pierwszym uruchomieniu pozwól na aparat.

Potrzebny jest Android 8.0 lub nowszy oraz dostęp do internetu przy starcie (kurs NBP). OCR działa już na telefonie, bez Google Play.

## Jak to działa

- **Kamera:** CameraX, zawsze tylna.
- **Odczyt etykiety:** Google ML Kit Text Recognition — na telefonie, bez internetu i bez własnego backendu.
- **Kurs walut:** jedno zapytanie do [API NBP](https://api.nbp.pl) przy starcie (`tabela A`, euro). Potem przeliczenie jest lokalne.
- **Dialog:** nazwa i gramatura z metki, cena EUR + cena PLN, kurs z datą tabeli NBP, plus surowy tekst z etykiety do weryfikacji.

Aplikacja pokazuje to, co jest na metce. Nie zgaduje opinii o produkcie ani danych spoza etykiety.

## Uruchomienie

1. Otwórz folder projektu w [Android Studio](https://developer.android.com/studio) (Ladybug / nowszy).
2. Poczekaj na synchronizację Gradle.
3. Podłącz telefon z Androidem 8.0+ albo włącz emulator z aparatem.
4. Run → `app`.

Przy pierwszym starcie system zapyta o dostęp do aparatu.

## Moduły

- `core` — parser ceny / gramatury / nazwy oraz formatowanie EUR i PLN (z testami jednostkowymi).
- `app` — kamera, OCR na żywo, kurs NBP, interfejs.

Testy parsera:

```bash
./gradlew :core:test
```
