# Dev-Setup

Diese Anleitung beschreibt den vollständigen Weg von einem frischen Clone bis
zur laufenden Anwendung. Sie ist die Referenz, um die lokale Umgebung
reproduzierbar aufzusetzen.

## Kurzfassung

```bash
git clone https://github.com/Medi-App-Solution/med-due-backend.git
cd med-due-backend
cp .env.example .env
# Passwörter in .env ersetzen
docker compose up -d --build
./mvnw spring-boot:run
```

Danach sind die Endpunkte unter `http://localhost:8080` erreichbar.

## Voraussetzungen

| Werkzeug | Version | Prüfen |
| --- | --- | --- |
| Git | aktuell | `git --version` |
| JDK | 25 (Temurin oder kompatibel) | `java -version` |
| Docker Engine | aktuell | `docker --version` |
| Docker Compose | v2 | `docker compose version` |

Maven muss nicht installiert werden. Der Maven Wrapper (`./mvnw`) lädt die
benötigte Maven-Version beim ersten Aufruf. Eine lokale PostgreSQL-Installation
ist nicht nötig; die Datenbank läuft in Docker.

Der Port `5432` muss lokal frei sein. Falls bereits ein PostgreSQL auf dem Host
läuft, entweder stoppen oder `DB_PORT` in `.env` auf einen freien Port setzen.

## 1. Repository klonen

```bash
git clone https://github.com/Medi-App-Solution/med-due-backend.git
cd med-due-backend
```

## 2. Umgebungsvariablen anlegen

```bash
cp .env.example .env
```

Alternativ erzeugt `./scripts/setup-env.sh` die Datei mit zufälligen Passwörtern
und einem JWT-Secret und prüft alle Pflichtwerte. `./scripts/setup-env.sh check`
prüft eine vorhandene Datei, ohne sie zu ändern.

`.env` ist per `.gitignore` ausgeschlossen und darf niemals committet werden.
Die Passwörter und das JWT-Secret müssen ersetzt werden:

```dotenv
DB_HOST=localhost
DB_PORT=5432
DB_NAME=med_due
DB_USER=med_due_app
DB_PASSWORD=<runtime-passwort>
SPRING_FLYWAY_USER=med_due_owner
SPRING_FLYWAY_PASSWORD=<migration-passwort>
JWT_SECRET=<zufallswert>
JWT_EXPIRATION=1h
```

Passwörter lassen sich lokal erzeugen:

```bash
openssl rand -base64 24
```

Die Anwendung nutzt zwei Rollen:

- `med_due_owner` führt Flyway-Migrationen aus.
- `med_due_app` stellt die Laufzeitverbindungen der Anwendung.

`DB_PASSWORD` und `SPRING_FLYWAY_PASSWORD` sind für Docker Compose Pflichtfelder.
Ohne sie bricht der Start mit einer Meldung wie
`Set DB_PASSWORD in .env` ab.

Optional kann `DB_URL` gesetzt werden. Ohne `DB_URL` wird die JDBC-URL aus
`DB_HOST`, `DB_PORT` und `DB_NAME` zusammengesetzt.

## 3. Datenbank starten

```bash
docker compose up -d --build
```

Der erste Start baut das PostgreSQL-Image und initialisiert die Datenbank.
Die Initialisierung erzeugt die App-Rolle und deren Rechte. Prüfen, ob der
Container gesund ist:

```bash
docker compose ps
docker compose logs -f postgres
```

`docker compose ps` muss für `postgres` den Status `healthy` zeigen.

## 4. Anwendung starten

```bash
./mvnw spring-boot:run
```

Spring Boot liest `.env` automatisch ein. Flyway wendet beim Start alle
Migrationen aus `src/main/resources/db/migration` an. Hibernate validiert das
Schema nur und erzeugt es nicht selbst.

Warten, bis die Anwendung gestartet ist. Danach die Endpunkte prüfen:

```bash
curl -fsS http://localhost:8080/actuator/health
curl -fsS http://localhost:8080/actuator/info
curl -fsS http://localhost:8080/api/v1/info
```

Der Health-Endpunkt muss `"status":"UP"` liefern.
