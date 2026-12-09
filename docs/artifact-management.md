# Verwalten und versionieren von Artefakten – Backend

Diese Dokumentation beschreibt die Konfiguration im Repository. Sie ist kein
Nachweis für einen bereits erfolgreichen Release-Lauf.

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
als die Kombination aus Konfiguration, Tests und gebautem Artefakt. Diese
Dokumentation behauptet keinen bereits durchgeführten Lauf.

## Weitere Dokumentation

- [Test- und Build-Pipeline](testing-pipeline.md)
- [Sourcecode- und Artefaktverwaltung im Team](team-development.md)
- [Datenbank und Migrationen](database-setup.md)
