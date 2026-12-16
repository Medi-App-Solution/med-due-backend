# Verwalten und versionieren von Artefakten – Backend

Diese Dokumentation beschreibt die Konfiguration im Repository und die
Auslieferungsprüfung für den veröffentlichten Release `v0.2.0`.

## Artefakte und Ablage

| Artefakt | Inhalt und Ablage | Aufbewahrung |
| --- | --- | --- |
| `med-due-backend-VERSION.jar` | Ausführbares Spring-Boot-JAR; zunächst `target/`, geprüft in `dist/`; als Actions-Artefakt und bei Releases zusätzlich als GitHub-Release-Anhang | Actions: 14 Tage; Release: keine automatische Löschung eingerichtet |
| Container-Image | Enthält exakt dasselbe JAR unter `/app/app.jar`; `ghcr.io/medi-app-solution/med-due-backend:VERSION` | Keine automatische Löschung in dieser Pipeline eingerichtet |
| `release-metadata.json` | Version, vollständiger Quell-Commit, Buildnummer, Run-ID, Pipeline-Link und Image-Referenz; zusammen mit dem JAR abgelegt | Wie das jeweilige Dateipaket |
| `SHA256SUMS` | SHA-256-Prüfsummen für JAR und Metadaten | Wie das jeweilige Dateipaket |
| Testberichte | Surefire- und Failsafe-Berichte, bei Fehlern als `test-reports-RUN_ID` in Actions | 14 Tage |

Actions-Dateipakete heissen bei Releases
`med-due-backend-VERSION-RUN_ID`, auf `main` weiterhin
`med-due-backend-jar`. GitHub Releases verwenden `vVERSION`. Der Registry-Tag
enthält nur `VERSION`, beispielsweise `1.4.0`. Es werden keine beweglichen
Tags wie `latest`, Branchname oder Kurz-SHA mehr veröffentlicht.

Auf `main` bleibt die Projektversion aus `pom.xml` bestehen. Auch dort wird ein
Dateipaket mit Prüfsummen und Metadaten gebaut; `image` ist in diesen Metadaten
`null`, weil kein Image veröffentlicht wird. Lokale Build-Verzeichnisse sind
keine dauerhafte Artefaktablage.

## Versionsregeln

Die Pipeline liest alle Tags aus der vollständigen Git-Historie. Es zählen nur
Tags im exakten Format `vMAJOR.MINOR.PATCH`, ohne führende Nullen. Sie vergleicht
die drei Zahlen numerisch, nicht alphabetisch und nicht nach Erstellungsdatum.
Beispielsweise ist `v1.10.0` höher als `v1.9.9`. Tags wie `build-42`,
`v1.4.0-rc1` oder `v1.4.0+build.42` werden ignoriert.

Ohne passenden Tag dient die eigene Projektversion in `pom.xml` als Basis.
Ein vorhandenes `-SNAPSHOT` wird für die Berechnung entfernt. Andere
Versionsformate führen ohne gültige Tags zu einem Fehler.

| Auslöser | Verhalten bei Basis `1.3.2` |
| --- | --- |
| Push auf `feature/**` | Minor erhöhen, Patch auf 0: `1.4.0` |
| Push auf `fix/**` oder `bugfix/**` | Patch erhöhen: `1.3.3` |
| Manueller Start mit bestehendem `v2.0.0` | Nur nächste Major-Version erlaubt; Minor und Patch müssen 0 sein |
| Push auf `main` | Tests, JAR- und Container-Build; kein Tag, Registry-Push oder GitHub Release |
| Tag-Push | Startet diesen Workflow nicht |
| Andere Branches | Kein automatischer Start dieses Workflows |

Der manuelle Ziel-Tag wird bei der Basissuche ausgenommen. Bei Basis `1.3.2`
sind `v3.0.0`, `v2.1.0` und `v2.0.1` ungültig. Existiert ausser dem Ziel-Tag
kein stabiler Tag, gilt die Projektversion aus dem getaggten Commit als Basis.
Ein höherer stabiler Tag aus einem anderen Branch zählt ebenfalls.

Jeder ausgeführte Feature- oder fix-Push kann einen Release erzeugen, auch
vor dem Merge des Pull Requests. Die Prüfung der Branchbezeichnung ersetzt
keine fachliche Freigabe.

## Pipeline und Prüfungen

`.github/workflows/main.yml` hat den Job **Test, build and release**. Die
bisherigen Aufgaben laufen darin nacheinander, damit der gemeinsame
Release-Lock die gesamte Berechnung und Veröffentlichung umfasst.

| Schritt | Aufgabe |
| --- | --- |
| Checkout und Release-Tests | Vollständige Historie und Tags laden; Python-Tests der Release-Skripte ausführen |
| Version und Commit bestimmen | Vor Java-Build und Tests; bei manuellem Start den Tag bis zum Commit auflösen |
| Java einrichten und Commit auschecken | Vorhandene Java/Maven-Action verwenden; exakt den ermittelten Commit auschecken |
| Release-Version setzen | Nur im Arbeitsverzeichnis: eigene Maven-Version und `app.version` ändern; kein Versions-Commit |
| Maven-Cache vorbereiten | `./mvnw -B -ntp dependency:go-offline` |
| Tests | Docker verlangen; `./mvnw -B -ntp verify -DskipITs`, danach `./mvnw -B -ntp verify -DskipUTs` |
| JAR bauen und prüfen | `package -DskipTests` nach erfolgreichen Tests; genau ein nicht leeres JAR, ZIP-Integrität und eingebettete Versionen prüfen |
| Metadaten erstellen | JAR und JSON nach `dist/` kopieren, Vollständigkeit prüfen, Prüfsummen erstellen und kontrollieren |
| Container bauen und prüfen | Bei Releases Docker-Ziel `release` mit genau diesem JAR; JAR aus dem Image kopieren und bytegenau vergleichen; auf `main` vorhandenen lokalen Multi-Stage-Build prüfen |
| Dateipaket ablegen | Erst nach erfolgreichen Tests und Builds als Actions-Artefakt hochladen |
| Release veröffentlichen | Existenz prüfen, automatischen Tag reservieren, Draft mit Anhängen erstellen, Image pushen und prüfen, dann Draft veröffentlichen |

Die Datenbank-Migrationstests gehören aktuell zur Surefire-Testgruppe. Sie
verwenden Testcontainers und können ohne Docker übersprungen werden. Deshalb
verlangt der Main-Workflow vor den Tests einen erreichbaren Docker-Daemon.
Die PR-Pipeline prüft zusätzlich zur bisherigen Java-Testaufteilung die
Release-Skripte. Sie veröffentlicht keine Releases und baut kein Container-Image.

Im Release-JAR werden Maven-Version, Spring-Boot-Build-Informationen und
`app.version` kontrolliert. Dadurch ist die Versionsänderung im Inhalt des
Artefakts vorhanden. Der Container erhält dieselbe Version und den Commit als
OCI-Labels. Es werden keine neuen Bibliotheken oder Registries eingeführt.

## Manueller Major-Release

Beispiel: Der numerisch höchste andere stabile Tag ist `v1.3.2`. Die neue
Pipeline muss bereits im gewählten Workflow-Branch verfügbar sein. Der
getaggte Commit muss die von der Pipeline erwartete Maven-/Spring-Boot-Struktur
enthalten. Vorher Pull Request, Review und Tests abschliessen.

```bash
git fetch origin --tags
git switch main
git pull --ff-only origin main
git log -1 --oneline
# Gewünschten Commit prüfen, dann selbst taggen:
git tag -a v2.0.0 -m "Major release 2.0.0"
git push origin refs/tags/v2.0.0
# Der Tag-Push allein startet kein Release.
gh workflow run main.yml --ref main -f release_tag=v2.0.0
```

Alternativ in GitHub unter **Actions → Main → Run workflow** den
Workflow-Branch `main` wählen und `release_tag` auf `v2.0.0` setzen. Der
Workflow-Branch liefert die Ablaufdefinition; gebaut wird der Commit von
`v2.0.0`, auch wenn `main` inzwischen weitergelaufen ist. Der Tag wird direkt
vor der Veröffentlichung nochmals gegen den geplanten Commit geprüft.

## Auslieferung nach Railway (vorgesehener Ablauf)

GitHub Actions veröffentlicht das geprüfte Backend-Image in der GitHub Container
Registry. Nach der Freigabe übernimmt der Railway-Dienst `med-due-backend` im
Projekt `miraculous-comfort` genau dieses Image. Der Dienst ist angelegt. Die
Image-Übernahme und ein erfolgreicher Release-Deploy stehen noch aus.

1. Das freigegebene GitHub Release öffnen und die Image-Referenz aus
   `release-metadata.json` sowie den Digest aus dem Actions-Log übernehmen.
2. In Railway unter **Settings → Source** das GHCR-Image für diese Version
   hinterlegen. Bei einem privaten Image braucht Railway Registry-Lesezugriff
   und einen dafür geeigneten Tarif. PostgreSQL, `JWT_SECRET` und
   `GOOGLE_WEB_CLIENT_ID` werden über die Servicevariablen konfiguriert.
3. Das Deployment anwenden. Über den geschützten Testerzugang prüfen, ob
   `/actuator/health` den Status `UP` meldet und `version` unter `/api/v1/info`
   der freigegebenen Version entspricht. GitHub Release, Image-Digest und
   Railway-Deployment als Nachweis festhalten.

Der Ablauf ist als manuelle Freigabe beschrieben. Der GitHub-Workflow
veröffentlicht das Artefakt. Der anschliessende Railway-Deploy verwendet das
bereits gebaute Image und kann unabhängig geprüft werden.

[Railway-Dokumentation zu privaten Container-Registries](https://docs.railway.com/builds/private-registries)

## Rechte und Schutz vor Überschreiben

Der Main-Job erhält über `GITHUB_TOKEN` `contents: write` für Tags und Releases
sowie `packages: write` für GHCR. Es wird kein persönlicher Token benötigt.
Die vorhandenen Repository-Variablen `JAVA_VERSION` und `JAVA_DISTRIBUTION`
werden weiter verwendet. Der PR-Gate bleibt bei `read-all`.

Wer Dateien, Releases und Images lesen darf, hängt von der tatsächlichen
Repository- und Package-Sichtbarkeit sowie deren Zugriffsrechten ab. Diese
Einstellungen werden hier nicht geändert. Das GHCR-Package muss dem Workflow
Schreibzugriff erlauben. Organisationseinschränkungen können Schreibaktionen
mit `GITHUB_TOKEN` verhindern; ein solcher Fehler bricht den Release ab.

Alle Main-Läufe teilen `concurrency.group: backend-release`, unabhängig vom
Branch. Ein laufender Release wird nicht zugunsten eines neueren Laufs
abgebrochen. GitHub kann einen wartenden Lauf durch einen neueren ersetzen;
die Gruppe garantiert keine FIFO-Warteschlange und keinen Release für jeden
schnell aufeinanderfolgenden Push.

Vor der Veröffentlichung werden bestehende GitHub Releases (auch Drafts) und
GHCR-Versionstags geprüft. Nur HTTP 404 bedeutet „fehlt“; Authentifizierungs-
und Serverfehler brechen ab. Automatische Git-Tags werden ohne Force angelegt
und gepusht. Release-Dateien werden ohne `--clobber` hochgeladen.

Dieser Schutz gilt innerhalb dieser Pipeline. GHCR erzwingt hier keine
unveränderlichen Tags. Andere Workflows und Personen mit Schreibrechten dürfen
Versions-Tags nicht verändern oder gleichzeitig unter denselben Tags
veröffentlichen. Technische Rechte und Tag-Regeln müssen dazu separat im
Repository beziehungsweise Package eingerichtet werden.

## Fehler und Wiederholungen

Tests und Builds müssen erfolgreich sein, bevor Release-Dateien in Actions
abgelegt oder ein Release veröffentlicht werden. Bei Releases ist die zusätzliche
Actions-Kopie optional. Die Release-Anhänge und das GHCR-Image sind verpflichtend.
Auf `main` bleibt der Upload des Actions-Dateipakets verpflichtend. Bereits abgelegte
Actions-Dateien können trotzdem für die Fehlersuche verfügbar sein.

Git-Tags, GitHub Releases und GHCR können nicht gemeinsam atomar veröffentlicht
werden. Die Pipeline reserviert deshalb die Version durch den Git-Tag und
legt zuerst einen Draft mit Dateien an. Danach folgt das Image. Erst bei
erfolgreichem Push und lesbarem Registry-Manifest wird der Draft veröffentlicht.
Nach einem Fehler können ein Tag, Draft, Anhänge oder ein Image zurückbleiben.
Die Pipeline löscht sie nicht automatisch und überschreibt nichts.

**Re-run jobs** ist für Release-Läufe absichtlich gesperrt (`run_attempt > 1`).
Dadurch berechnet ein alter Lauf nach anderen Releases keine neue Version für
den alten Commit. Auf `main` bleiben Wiederholungen ohne Release möglich.

- Fehler vor Reservierung: Ursache beheben. Automatische Releases mit einem
  neuen Push starten; ein Major-Release mit einem neuen manuellen Start und
  demselben Tag, sofern dieser weiterhin die nächste Major-Version ist.
- Fehler nach Reservierung: Maintainer prüft Lauf, Commit, Draft, Dateien und
  Registry. Eine automatische Wiederveröffentlichung derselben Version gibt es
  nicht. Bei Feature/fix kann die verbrauchte Version bestehen bleiben und
  ein neuer Push die nächste Version erzeugen.
- Teilweiser Major-Release: Entweder die vorhandene Veröffentlichung kontrolliert
  fertigstellen oder ausschliesslich die unvollständigen, noch nicht freigegebenen
  Release-/Package-Einträge bereinigen. Den Quell-Tag beibehalten. Danach kann
  ein neuer manueller Start mit demselben Tag erfolgen, wenn keine Release- oder
  Image-Einträge mehr existieren und die Major-Prüfung weiterhin erfüllt ist.
- Bereits erfolgreich veröffentlichte Versionen bleiben bestehen. Korrekturen
  erhalten eine neue Version. Es erfolgt kein automatischer Rollback.

## Rückverfolgbarkeit und geeignete Nachweise

Vom GitHub Release führen Tag, Notiz und `release-metadata.json` zum vollständigen
Commit und Actions-Lauf. Buildnummer und Pipeline-Link identifizieren den Build.
Das Image trägt Version und Commit als Labels. Der Registry-Digest identifiziert
den gespeicherten Image-Inhalt; er wird im Push-/Inspect-Log sichtbar.

Prüfsummen nach dem Download im selben Ordner prüfen:

```bash
sha256sum --check SHA256SUMS
# Auf macOS alternativ:
shasum -a 256 --check SHA256SUMS
```

Geeignete Nachweise für das Kriterium sind die Workflow-Datei, Release-Skripte
und deren Tests sowie nach einem tatsächlichen Lauf: erfolgreicher Test-/Build-
Log, Actions-Dateipaket, Release-Seite, GHCR-Version mit Digest und eine
Prüfsummenprüfung. Ein Screenshot allein belegt die Versionslogik weniger gut
als die Kombination aus Konfiguration, Tests und gebautem Artefakt.

## 5.4 Paketieren und Auslieferungsprozess

Der Smoke-Test zieht das veröffentlichte Image aus GHCR und startet es
mit einer frischen PostgreSQL-Datenbank. Der Digest fixiert den Image-Inhalt
für Wiederholungen. Die Links zum Release, Paket und Build stehen im
Testprotokoll unten.

### Image und Datenbank vorbereiten

Voraussetzungen sind ein laufender Docker-Daemon, Docker Compose, `curl`,
`jq` und Lesezugriff auf das private GHCR-Paket. Für GHCR mit einem GitHub-Konto
mit Paketzugriff und einem Classic-PAT mit `read:packages` anmelden.
Den Token bei der Passwortabfrage eingeben.

```bash
docker login ghcr.io --username '<github-benutzer>'
```

Die folgenden Befehle im Repository-Stamm in derselben Bash-Sitzung ohne
exportierte `DB_*`- oder `SPRING_FLYWAY_*`-Variablen ausführen. Die Host-Ports
`15432` und `18080` müssen frei sein.

```bash
version=0.2.0
digest=sha256:457aa723cb7da897add05171a413082f3b38df5d4ecba4d7aedb05fc98f75064
image="ghcr.io/medi-app-solution/med-due-backend@$digest"
docker pull --platform linux/amd64 "$image"
```

Die Testkonfiguration basiert auf [`.env.example`](../.env.example).
In der temporären Datei beide Passwort-Platzhalter durch Testpasswörter
ersetzen und `DB_PORT` für den Host auf `15432` setzen.

```bash
project="med-due-smoke-$(date +%s)-$$"
smoke_dir=$(mktemp -d)
env_file="$smoke_dir/smoke.env"
cp .env.example "$env_file"
${EDITOR:-vi} "$env_file"
```

```dotenv
DB_HOST=localhost
DB_PORT=15432
DB_NAME=med_due
DB_USER=med_due_app
DB_PASSWORD=<app-testpasswort>
SPRING_FLYWAY_USER=med_due_owner
SPRING_FLYWAY_PASSWORD=<flyway-testpasswort>
```

Das separate Compose-Projekt erhält ein frisches Volume. Das Init-Skript
richtet beim ersten Start die App-Rolle und ihre Rechte ein. Flyway führt
die Schema-Migrationen beim Backend-Start als `med_due_owner` aus.
`DB_URL` darf in der Testdatei nicht gesetzt sein. Datasource und Flyway
bilden die JDBC-Adresse so aus Host, Port und Datenbankname.

```bash
docker compose --env-file "$env_file" -p "$project" \
  up -d --build --wait --wait-timeout 120 postgres

docker compose --env-file "$env_file" -p "$project" exec -T postgres sh -ec '
  PGPASSWORD="$DB_PASSWORD" psql -h postgres -p 5432 -U "$DB_USER" -d "$POSTGRES_DB" -c "SELECT 1;"
  PGPASSWORD="$POSTGRES_PASSWORD" psql -h postgres -p 5432 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT 1;"
'
```

Der Backend-Container tritt dem Compose-Netz `${project}_default` bei. Darin
löst Docker `postgres` zum gleichnamigen Compose-Dienst auf, der auf Port
`5432` lauscht. `15432` ist der veröffentlichte Port auf dem Host. Deshalb
überschreibt der Startbefehl `DB_HOST` und `DB_PORT` aus der Testdatei.

```bash
container="${project}-backend"
docker run -d --name "$container" --platform linux/amd64 \
  --network "${project}_default" --env-file "$env_file" \
  -e DB_HOST=postgres -e DB_PORT=5432 \
  -p 127.0.0.1:18080:8080 "$image"
```

### HTTP-Prüfungen

[`application.yml`](../src/main/resources/application.yml) stellt Actuator
Health auf dem Anwendungsport `8080` bereit. Erwartet wird HTTP 200 mit
`status: UP`. Der [StatusController](../src/main/java/com/medapp/backend/status/StatusController.java)
liefert unter `/api/v1/info` HTTP 200. Der
[StatusService](../src/main/java/com/medapp/backend/status/StatusService.java)
liefert dabei `name: med-due-backend`, `version: 0.2.0` und `status: UP`.
Der Workflow setzt `app.version` vor dem Paketieren auf die Release-Version.

```bash
base_url=http://127.0.0.1:18080
health_code=$(curl -fsS --retry 20 --retry-all-errors --retry-max-time 60 \
  --max-time 5 -o "$smoke_dir/health.json" -w '%{http_code}' "$base_url/actuator/health") &&
  test "$health_code" = 200 &&
  jq -e '.status == "UP"' "$smoke_dir/health.json"

info_code=$(curl -fsS --max-time 5 \
  -o "$smoke_dir/info.json" -w '%{http_code}' "$base_url/api/v1/info") &&
  test "$info_code" = 200 &&
  jq -e --arg version "$version" \
    '.name == "med-due-backend" and .version == $version and .status == "UP"' \
    "$smoke_dir/info.json"
```

Beide Prüfketten müssen mit Exit-Code `0` enden. Bei einem Startfehler
helfen `docker logs "$container"` und
`docker compose --env-file "$env_file" -p "$project" logs postgres`.

### Testprotokoll

| Feld | Nachweis |
| --- | --- |
| Release-Version | [`v0.2.0`](https://github.com/Medi-App-Solution/med-due-backend/releases/tag/v0.2.0) |
| GHCR-Tag und Image-Digest | [`0.2.0`](https://github.com/Medi-App-Solution/med-due-backend/pkgs/container/med-due-backend/1729035822?tag=0.2.0), `sha256:457aa723cb7da897add05171a413082f3b38df5d4ecba4d7aedb05fc98f75064` |
| Veröffentlichung | [Actions-Lauf 48256666629](https://github.com/Medi-App-Solution/med-due-backend/actions/runs/48256666629), erfolgreich |
| Testdatum | Offen |
| `GET /actuator/health` | Offen. Erwartet: HTTP 200 und `status: UP`. |
| `GET /api/v1/info` | Offen. Erwartet: HTTP 200 und die oben beschriebenen JSON-Felder. |

Der Pull scheiterte am lokalen Docker-Credential-Helper. Auch der Zugriff auf
den Docker-Daemon war in der Ausführungsumgebung gesperrt. Für den Testnachweis
das tatsächliche Datum, die HTTP-Statuscodes und die geprüften JSON-Felder im
Protokoll festhalten und es beim Release-PR oder Issue verlinken.
Nach der Prüfung den Testcontainer und das separate Compose-Projekt abbauen.
`--volumes` entfernt dabei die eigens für diesen Lauf angelegte Testdatenbank.

```bash
docker rm -f "$container"
docker compose --env-file "$env_file" -p "$project" down --volumes
rm -f "$env_file"
```

## Weitere Dokumentation

- [Test- und Build-Pipeline](testing-pipeline.md)
- [Sourcecode- und Artefaktverwaltung im Team](team-development.md)
- [Datenbank und Migrationen](database-setup.md)
