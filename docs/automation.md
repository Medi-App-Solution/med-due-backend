# Automatisierung und Umgebungsvariablen – Backend

Wiederkehrende Aufgaben laufen lokal über ein `Makefile` und Bash-Skripte.
Die Pipeline verwendet dieselben Maven- und Docker-Aufrufe in GitHub Actions.
Dieses Dokument beschreibt die Targets und die benötigten Variablen.

## Werkzeuge

| Werkzeug | Aufgabe |
| --- | --- |
| GNU Make | Führt die Targets im `Makefile` aus. |
| Bash | Führt `scripts/setup-env.sh` aus. |
| `Makefile` | Einheitliche Targets für Lint, Build, Test, Datenbank und Container. |
| `scripts/setup-env.sh` | Erzeugt `.env` mit zufälligen Passwörtern und prüft Pflichtwerte. |
| Maven Wrapper (`./mvnw`) | Build, Tests, Spotless und Checkstyle; keine lokale Maven-Installation nötig. |
| Docker Compose | Lokale PostgreSQL-Datenbank für Entwicklung und Testcontainers. |
| GitHub Actions | Lint (`lint.yml`), Tests (`pr-gate.yml`) und Release/Deployment (`main.yml`). |
| Python 3 | Führt die Tests der Release-Skripte aus. |
| `scripts/release.py` | Versionierung, Artefaktprüfung und Metadaten in der Pipeline. |

`make help` listet alle Targets.

## Lokale Targets

| Target | Aktion |
| --- | --- |
| `make env` | Erstellt `.env` aus `.env.example` und generiert Passwörter und JWT-Secret. |
| `make env-check` | Prüft, ob `.env` existiert und alle Pflichtwerte gesetzt sind. |
| `make lint` | `./mvnw spotless:check checkstyle:check` |
| `make format` | `./mvnw spotless:apply` |
| `make build` | `./mvnw clean package`; erzeugt das JAR in `target/`. |
| `make test` | Unit- und Integrationstests (`./mvnw verify`). |
| `make test-unit` | Nur Unit-Tests (`./mvnw verify -DskipITs`). |
| `make test-it` | Nur Integrationstests (`./mvnw verify -DskipUTs`); Docker muss laufen. |
| `make release-tests` | Tests der Release-Skripte mit Python. |
| `make db-up` / `make db-down` | Startet oder stoppt PostgreSQL aus `compose.yaml`. |
| `make db-logs` | Folgt den PostgreSQL-Logs. |
| `make run` | Startet die Anwendung mit `./mvnw spring-boot:run`. |
| `make docker-build` | Baut das lokale Image, Standardname `med-due-backend:local`. |
| `make ci` | Führt Release-Tests, Lint, Tests, Build und Container-Build aus. |
| `make release TAG=v2.0.0` | Startet den manuellen Major-Release-Workflow über `gh`. |
| `make clean` | Entfernt `target/` und `dist/`. |

`make db-up` und `make run` rufen zuerst `make env-check` auf. `make test`
überspringt Datenbanktests nur dann, wenn Docker nicht erreichbar ist; in CI
wird Docker ausdrücklich verlangt.

## Umgebungsvariablen für den Betrieb

Die Laufzeitkonfiguration liegt in `.env`. Die Datei ist in `.gitignore`
ausgeschlossen und darf nie committet werden. Vorlage ist `.env.example`.

| Variable | Pflicht | Zweck |
| --- | --- | --- |
| `DB_HOST` | ja | PostgreSQL-Host, lokal `localhost`. |
| `DB_PORT` | ja | PostgreSQL-Port, lokal `5432`. |
| `DB_NAME` | ja | Datenbankname, lokal `med_due`. |
| `DB_USER` | ja | Laufzeitrolle, lokal `med_due_app`. |
| `DB_PASSWORD` | ja | Passwort der Laufzeitrolle. |
| `SPRING_FLYWAY_USER` | ja | Eigentümerrolle für Migrationen, lokal `med_due_owner`. |
| `SPRING_FLYWAY_PASSWORD` | ja | Passwort der Eigentümerrolle. |
| `JWT_SECRET` | ja | HMAC-SHA256-Schlüssel, mindestens 32 Bytes. |
| `JWT_EXPIRATION` | nein | Gültigkeitsdauer der Access-Tokens, Standard `1h`. |
| `DB_URL` | nein | Vollständige JDBC-URL; überschreibt die Werte aus Host, Port und Name. |
| `CATALOG_IMPORT_ENABLED` | nein | Import des Medikamentenkatalogs von Swissmedic, Standard `true`. |
| `SWAGGER_ENABLED` | nein | Swagger UI unter `/swagger-ui.html`, Standard `false`. Nur lokal einschalten. |
| `FCM_PROJECT_ID` | nein | Firebase-Projekt-ID. Leer: Push ist deaktiviert. |
| `FCM_CREDENTIALS_FILE` | nein | Pfad zum Service-Account-Schlüssel. Leer: Application Default Credentials. |
| `PUSH_CRON` | nein | Spring-Cron des Erinnerungs-Jobs, Standard `0 0 8 * * *`. |
| `PUSH_ZONE` | nein | Zeitzone für Cron und «heute», Standard `Europe/Zurich`. |
| `PUSH_CATCH_UP_DAYS` | nein | Nachgeholte Tage nach einem Ausfall, Standard `3`, höchstens `14`. |

`PUSH_CRON` enthält Leerzeichen. Die Variable gehört deshalb in die Umgebung
des Prozesses und nicht in `.env`, weil die Datei auch von der Shell geladen
wird.

Spring Boot importiert `.env` über `spring.config.import`. Docker Compose liest
dieselbe Datei und bricht bei fehlenden Passwörtern ab. Details stehen in
[database-setup.md](database-setup.md).

### .env verwalten

```bash
./scripts/setup-env.sh        # oder: make env
./scripts/setup-env.sh check  # oder: make env-check
```

`init` überschreibt eine vorhandene `.env` nicht. Ist die Datei ungültig,
meldet das Skript die betroffenen Schlüssel; die Datei wird dann bewusst
gesichert oder gelöscht und neu erzeugt. `check` akzeptiert weder leere Werte
noch die Platzhalter `change-me-*`. `init` ersetzt beide Datenbankpasswörter
und `JWT_SECRET`; die Datei wird mit `chmod 600` geschützt.

## Umgebungsvariablen für Lint, Build und Test

Lokal braucht Maven nur ein installiertes JDK. Der Maven Wrapper lädt Maven
selbst. Das `Makefile` setzt folgende überschreibbare Variablen:

| Variable | Standard | Verwendung |
| --- | --- | --- |
| `JAVA_VERSION` | `25` | Build-Argument des Dockerfiles. |
| `IMAGE` | `med-due-backend:local` | Image-Name für `make docker-build`. |
| `TAG` | leer | Ziel-Tag für `make release`. |

Beispiel:

```bash
make build JAVA_VERSION=25
make docker-build IMAGE=med-due-backend:test
```

In GitHub Actions kommen die JDK-Werte aus den Repository-Variablen
`JAVA_VERSION` und `JAVA_DISTRIBUTION`. Die Workflows setzen außerdem die von
GitHub bereitgestellten Variablen (`GITHUB_TOKEN`, `GITHUB_*`); diese werden
nicht lokal benötigt.

## Deployment

Deployment und Release laufen ausschließlich in GitHub Actions:

- Pushes auf `feature/**`, `fix/**` und `bugfix/**` starten `main.yml` und
  veröffentlichen nach erfolgreichen Tests und Builds ein Release.
- Pushes auf `main` prüfen und bauen, veröffentlichen aber kein Release.
- Ein manueller Major-Release startet mit `make release TAG=v2.0.0` oder über
  **Actions → Main → Run workflow**. Der Tag muss vorher existieren.

Die Pipeline baut das geprüfte JAR, vergleicht es bytegenau mit dem
Container-Inhalt und veröffentlicht erst danach GitHub Release und GHCR-Image.
Details: [artifact-management.md](artifact-management.md).
