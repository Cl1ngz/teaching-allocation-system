# Konfiguracja bazy danych PostgreSQL (lokalnie: Windows, Linux, macOS)

Instrukcja przygotowania lokalnej bazy danych i połączenia z nią dla backendu Teaching Allocation System.

> Zakres: instalacja PostgreSQL, utworzenie bazy i użytkownika oraz konfiguracja połączenia przez zmienne środowiskowe.
>
> **Linux i macOS:** zalecaną drogą jest Docker Compose, czyli baza w kontenerze bez instalowania PostgreSQL w systemie. W katalogu głównym repozytorium skopiuj `.env.example` jako `.env` i uruchom `docker compose up -d db`. Jeśli backend uruchamiasz lokalnie, a w Dockerze działa tylko baza, wartości w `backend/.env` muszą zgadzać się z `POSTGRES_USER`, `POSTGRES_PASSWORD` i `POSTGRES_DB` z głównego `.env`, a w URL jest host `localhost` (sekcje 4 i 5). Jeśli wolisz lokalną instalację PostgreSQL, przy każdym kroku poniżej podano też polecenia dla basha.

## 1. Wymagania

- Java 21
- PostgreSQL 15 lub nowszy (Docker Compose używa wersji 15)
- Backend z katalogu `backend/` (Maven Wrapper jest w repozytorium)

## 2. Instalacja PostgreSQL

1. Pobierz instalator dla Windows ze strony <https://www.postgresql.org/download/windows/> (instalator EDB).
2. Uruchom instalator i zostaw komponenty: PostgreSQL Server, Command Line Tools i opcjonalnie pgAdmin 4. Stack Builder nie jest potrzebny.
3. Ustaw hasło dla superużytkownika `postgres` i **zapamiętaj je** (służy tylko do administracji, nie do aplikacji).
4. Zostaw domyślny port `5432`.
5. Zakończ instalację. Usługa PostgreSQL uruchamia się automatycznie z systemem.

Sprawdzenie, czy usługa działa (PowerShell):

```powershell
Get-Service -Name "postgresql*"
```

Status powinien mieć wartość `Running`. Jeśli polecenie `psql` nie jest rozpoznawane, dodaj do zmiennej `PATH` katalog `C:\Program Files\PostgreSQL\<wersja>\bin` i otwórz nowe okno terminala.

**Linux i macOS.** Zamiast instalatora EDB użyj menedżera pakietów:

```bash
# Linux (Debian/Ubuntu)
sudo apt install postgresql postgresql-client
sudo systemctl status postgresql

# macOS (Homebrew)
brew install postgresql@15
brew services start postgresql@15
brew services list
```

Po instalacji przez Homebrew komunikat instalatora podaje, jak dodać `psql` do `PATH`.

## 3. Utworzenie bazy i użytkownika aplikacji

Aplikacja nie łączy się jako `postgres`, tylko jako osobny użytkownik `tas_user` z dostępem do jednej bazy `tas_db` (te same nazwy co w `.env.example` w katalogu głównym).

1. Otwórz plik `backend/docs/create-database.sql` i zmień `tas_password` na własne hasło (opcjonalnie).
2. Uruchom skrypt (z katalogu głównego repozytorium):

```powershell
psql -U postgres -f backend/docs/create-database.sql
```

Linux i macOS (bash):

```bash
# Linux (Debian/Ubuntu): superużytkownik postgres przez sudo
sudo -u postgres psql < backend/docs/create-database.sql

# macOS (Homebrew): superużytkownikiem jest Twoje konto systemowe
psql postgres -f backend/docs/create-database.sql
```

Alternatywnie wykonaj polecenia ręcznie w `psql -U postgres` (Linux: `sudo -u postgres psql`, macOS: `psql postgres`):

```sql
CREATE USER tas_user WITH PASSWORD 'tas_password';
CREATE DATABASE tas_db OWNER tas_user ENCODING 'UTF8' TEMPLATE template0;
```

Sprawdzenie logowania nowym użytkownikiem (to samo polecenie działa w bashu):

```powershell
psql -U tas_user -h localhost -d tas_db -c "SELECT 1;"
```

## 4. Parametry połączenia

Dane dostępowe nie są przechowywane w kodzie. Konfiguracja (`application.properties`) odczytuje je ze zmiennych środowiskowych o tych samych nazwach, których używa `compose.yaml`:

| Zmienna                      | Opis                   | Wartość domyślna                          | Wymagana |
|------------------------------|------------------------|-------------------------------------------|----------|
| `SPRING_DATASOURCE_URL`      | URL JDBC bazy danych   | `jdbc:postgresql://localhost:5432/tas_db` | nie      |
| `SPRING_DATASOURCE_USERNAME` | Użytkownik bazy danych | brak                                      | **tak**  |
| `SPRING_DATASOURCE_PASSWORD` | Hasło użytkownika      | brak                                      | **tak**  |

Użytkownik i hasło celowo nie mają wartości domyślnych. Bez nich aplikacja nie wystartuje.

**Docker a uruchomienie lokalne.** Plik `.env.example` w katalogu głównym jest przeznaczony dla Docker Compose: URL ma w nim host `db`, czyli nazwę usługi w sieci Dockera. Przy uruchamianiu backendu bezpośrednio na komputerze użyj hosta `localhost` (patrz `backend/.env.example`).

## 5. Ustawienie zmiennych środowiskowych

### Opcja A: plik `.env` (zalecana lokalnie)

```powershell
cd backend
Copy-Item .env.example .env
```

Linux i macOS (bash):

```bash
cd backend
cp .env.example .env
```

Zawartość `backend/.env`:

```
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/tas_db
SPRING_DATASOURCE_USERNAME=tas_user
SPRING_DATASOURCE_PASSWORD=tas_password
```

Plik `.env` jest w `.gitignore` i **nie może trafić do repozytorium**. Backend wczytuje go automatycznie (`spring.config.import`).

### Opcja B: zmienne w sesji PowerShell

```powershell
$env:SPRING_DATASOURCE_USERNAME = "tas_user"
$env:SPRING_DATASOURCE_PASSWORD = "tas_password"
```

Linux i macOS (bash):

```bash
export SPRING_DATASOURCE_USERNAME=tas_user
export SPRING_DATASOURCE_PASSWORD=tas_password
```

Zmienne obowiązują tylko w bieżącym oknie terminala. Zmienne systemowe mają pierwszeństwo nad wartościami z pliku `.env`.

### Opcja C: IDE

W IntelliJ IDEA: *Run → Edit Configurations → Environment variables* i wpisz `SPRING_DATASOURCE_USERNAME=tas_user;SPRING_DATASOURCE_PASSWORD=tas_password`.

## 6. Uruchomienie i weryfikacja połączenia

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Linux i macOS (bash):

```bash
cd backend
./mvnw spring-boot:run
```

Połączenie działa poprawnie, jeśli:

1. Aplikacja startuje bez błędów, a w logach nie ma wyjątków związanych z `HikariPool` ani `PSQLException`. Przy pierwszym starcie na pustej bazie Flyway tworzy schemat (wpisy `Migrating schema "public" to version ...`).
2. Endpoint health zwraca status `UP` (HTTP `200 OK`):

```powershell
curl http://localhost:8080/api/v1/health
```

Oczekiwana odpowiedź:

```json
{"status":"UP","timestamp":"2026-11-25T16:30:00Z"}
```

Gdy baza przestanie odpowiadać po starcie aplikacji, endpoint zwróci HTTP `503 Service Unavailable` ze statusem `DOWN`. `/api/v1/health` korzysta z mechanizmu Spring Boot Actuator (tak jak `/actuator/health`), więc odzwierciedla realny stan serwisu i połączenia z bazą. Przy błędnych danych dostępowych aplikacja nie uruchomi się w ogóle (Hibernate łączy się z bazą już przy starcie).

## 7. Docker Compose a lokalny PostgreSQL

`compose.yaml` publikuje bazę z kontenera na porcie `5432` hosta. Jeśli lokalna usługa PostgreSQL też nasłuchuje na `5432`, `docker compose up` zgłosi konflikt portów. Przed uruchomieniem Dockera zatrzymaj lokalną usługę (`Stop-Service postgresql*` w PowerShellu uruchomionym jako administrator) albo użyj jednego ze środowisk naraz. Na Linuksie zatrzymasz lokalną usługę poleceniem `sudo systemctl stop postgresql`, a na macOS `brew services stop postgresql@15`.

## 8. Testy automatyczne

`.\mvnw.cmd test` (w bashu `./mvnw test`) nie wymaga uruchomionego PostgreSQL: testy jednostkowe i testy kontrolerów (`@WebMvcTest`) nie używają bazy.

Testy repozytoriów (np. `TeacherRepositoryTest`) działają na prawdziwym PostgreSQL: Testcontainers uruchamia na czas testów pustą bazę w kontenerze, Flyway wykonuje na niej migracje, a Hibernate sprawdza zgodność encji ze schematem. Dotyczy to także testów serwisów z sufiksem `IntegrationTest`. Wymagają działającego Docker Desktop; bez Dockera są pomijane, a pozostałe testy działają dalej.

## 9. Rozwiązywanie problemów


| Objaw | Przyczyna | Rozwiązanie |
|-------|-----------|-------------|
| `FATAL: password authentication failed for user "${SPRING_DATASOURCE_USERNAME}"` | Nie ustawiono zmiennych — nierozwiązany placeholder trafia do PostgreSQL jako dosłowny tekst | Utwórz `backend/.env` lub ustaw zmienne w sesji/IDE |
| `UnknownHostException: db` | W URL jest host `db` (konfiguracja Dockera) | Użyj `localhost` w `SPRING_DATASOURCE_URL` |
| `Connection to localhost:5432 refused` | Usługa PostgreSQL nie działa lub inny port | `Get-Service postgresql*`, uruchom usługę, sprawdź port w `SPRING_DATASOURCE_URL` |
| `password authentication failed for user "tas_user"` | Złe hasło | Ustaw to samo hasło w bazie i w `SPRING_DATASOURCE_PASSWORD` (`ALTER USER tas_user WITH PASSWORD '...';`) |
| `database "tas_db" does not exist` | Baza nie została utworzona | Wykonaj kroki z sekcji 3 |
| `.env` jest ignorowany | Backend uruchomiony z innego katalogu niż `backend/` lub katalog główny repozytorium | Uruchom z `backend/` albo z katalogu głównego repozytorium, albo ustaw zmienne w sesji/IDE |
| `/api/v1/health` lub `/actuator/health` zwraca `DOWN` | Brak połączenia z bazą | Sprawdź logi aplikacji i parametry z sekcji 4 |
| `docker compose up`: port 5432 zajęty | Lokalny PostgreSQL działa na tym samym porcie | Zobacz sekcję 7 |
| `psql` nie jest rozpoznawane | Brak w `PATH` | Dodaj `C:\Program Files\PostgreSQL\<wersja>\bin` do `PATH` |

Na Linuksie i macOS zamiast `Get-Service postgresql*` użyj `systemctl status postgresql` (Linux) lub `brew services list` (macOS). Gdy `psql` nie jest rozpoznawane, na Linuksie doinstaluj pakiet `postgresql-client`, a na macOS dodaj do `PATH` ścieżkę z komunikatu Homebrew.

## 10. Migracje schematu (Flyway)

Tabele tworzy Flyway przy starcie backendu z plików w `src/main/resources/db/migration`. Wykonane migracje zapisuje w tabeli `flyway_schema_history`, więc przy kolejnym starcie uruchamia tylko nowe. Pliki odpowiadają obszarom modelu danych z Confluence: `V1`–`V2` struktura i kadra (SF-14), `V3`–`V9` pozostałe obszary.

Nowa migracja to kolejny plik `V<numer>__<opis>.sql`, np. `V10__add_course_language.sql`. Migracji scalonej do `dev` nie edytujemy: Flyway porówna sumę kontrolną i aplikacja nie wystartuje. Zmiany robimy następną migracją.

Gdy lokalna baza jest w złym stanie (np. po zmianie niescalonej migracji): `docker compose down -v` albo `DROP SCHEMA public CASCADE; CREATE SCHEMA public;`.

## 11. Dane przykładowe (profil `dev`)

Słowniki (stopnie, stanowiska, formy zajęć, reguły pensum) ładują się zawsze. Dane przykładowe ładują się wyłącznie z profilem `dev` i obejmują:

- 7 jednostek organizacyjnych, 15 fikcyjnych nauczycieli i ich zatrudnienia (SF-16),
- rok akademicki `2026/2027` z semestrami zimowym i letnim,
- 10 przedmiotów w różnych jednostkach (w tym 3 wymagające stopnia `DR`), ich godziny dla form zajęć, oferty w obu semestrach, 43 grupy zajęciowe oraz przydziały (`DRAFT` i `APPROVED`, w tym grupę dzieloną 50/50 i 3 grupy bez przydziału),
- typy obowiązków (`DEV-*`) oraz obniżkę pensum (`teacher_duties` dla `DEV-T01`).

Plik `src/main/resources/db/dev-data/R__dev_sample_data.sql` opisuje w komentarzu wszystkie przypadki brzegowe. Każdy rekord przykładowy z `usos_id` używa prefiksu `DEV-` (typy obowiązków używają prefiksu `DEV-` w `code`).

**Włączenie.** W Dockerze w pliku `.env` ustaw `SPRING_PROFILES_ACTIVE=dev`. Jeśli masz starszy `.env`, dopisz tę linię z `.env.example`. Lokalnie: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` albo w IntelliJ w konfiguracji uruchomienia *Active profiles: dev*. W bashu: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`. Bez profilu baza ma tylko słowniki.

**Przeliczenie pensum po załadowaniu (SF-40).** Dane przykładowe nie zapisują snapshotów w `teacher_pensums` — po załadowaniu danych wywołaj przeliczenie pensum dla roku `2026/2027` (najpierw sprawdź `id` roku przez `GET /api/v1/academic-years`; na świeżej bazie to `1`):

```bash
curl -X POST http://localhost:8080/api/v1/academic-years/1/pensums/recalculate
```

W PowerShellu: `Invoke-RestMethod -Method Post http://localhost:8080/api/v1/academic-years/1/pensums/recalculate`. Po przeliczeniu lista obciążeń (`GET /api/v1/academic-years/1/workloads`) zawiera nauczycieli w każdym statusie: `UNDER`, `MET` oraz `OVER`.

**Odświeżenie.** Zmiana pliku `R__dev_sample_data.sql` powoduje, że przy następnym starcie z `dev` Flyway uruchomi go ponownie i doda brakujące rekordy, bez duplikatów. Żeby przywrócić dane do stanu początkowego, usuń je (niżej) i uruchom backend z `dev`.

**Usunięcie** (schemat i słowniki zostają):

```powershell
Get-Content backend/docs/dev-sample-data-cleanup.sql | docker exec -i tas-db psql -U tas_user -d tas_db
```

W bashu: `docker exec -i tas-db psql -U tas_user -d tas_db < backend/docs/dev-sample-data-cleanup.sql`. Lokalnie: `psql -U tas_user -h localhost -d tas_db -f backend/docs/dev-sample-data-cleanup.sql`. Pełny reset bazy: `docker compose down -v`.
