# Testing Pipeline – Backend

Die Workflows laufen auf GitHub Actions mit Ubuntu. Die Konfiguration beschreibt
das vorgesehene Verhalten; diese Dokumentation belegt keinen erfolgreichen Lauf.

## PR Gate (`.github/workflows/pr-gate.yml`)

Startet bei Pull Requests nach `main` oder manuell. Neue Pushes brechen ältere
PR-Läufe ab. Der Job **Warm up Caches** führt zuerst die Python-Tests der
Release-Logik aus und lädt dann die Maven-Abhängigkeiten. Danach laufen
**Unit Tests** (`./mvnw verify -DskipITs`) und **Integration Tests**
(`./mvnw verify -DskipUTs`) parallel. Bei Fehlern werden Testberichte hochgeladen.
Der PR-Gate veröffentlicht keine Artefakt-Releases oder Images und prüft
keinen Container-Build.

## Main (`.github/workflows/main.yml`)

Startet bei Pushes auf `main`, `feature/**`, `fix/**` und `bugfix/**`. Ein manueller Start
benötigt einen vorhandenen Major-Tag in `release_tag`. Ein Tag-Push allein
startet den Workflow nicht.

Der Job **Test, build and release** bestimmt zuerst Version und Commit. Er
führt danach Abhängigkeitsauflösung, Docker-Verfügbarkeitsprüfung, Unit- und
Integrationstests sowie den JAR- und Container-Build nacheinander aus.
Dateiartefakte werden auf Vollständigkeit, leere Dateien und eingebettete
Versionen geprüft. Die Pipeline erstellt Metadaten und SHA-256-Prüfsummen.
Beim Release wird das JAR im Container mit dem geprüften JAR verglichen.

Erst nach erfolgreichen Tests und Builds werden die Dateipakete für 14 Tage
in Actions abgelegt. Feature-/fix-Pushes und gültige manuelle Major-Läufe
veröffentlichen danach in GitHub Releases und der bestehenden GHCR-Registry.
`main` führt die Prüfungen und Builds aus, erstellt aber keinen Release und
pusht kein Image. Fehlgeschlagene Tests blockieren den Build. Die Maven-Ausgabe
bleibt im Job-Log sichtbar, auch wenn der Upload der Testberichte fehlschlägt.
Bei Releases ist die zusätzliche Actions-Kopie des Dateipakets optional.

Der Main-Workflow verlangt einen erreichbaren Docker-Daemon, damit die
Testcontainers-Datenbanktests nicht wegen fehlendem Docker übersprungen werden.
Die vorhandenen Testcontainers-Tests behalten ihr lokales Skip-Verhalten bei.

## Lokal prüfen

Die Authentifizierungs-Integrationstests liegen als Cucumber/Gherkin-Szenarien
unter `src/test/resources/features` und prüfen Registrierung sowie Anmeldung
über HTTP.

```bash
python3 -m unittest discover -s scripts/tests -v
./mvnw verify            # Unit- und Integrationstests
./mvnw verify -DskipITs  # Nur Surefire-Gruppe, einschliesslich Migrationstests
./mvnw verify -DskipUTs  # Nur Failsafe-Gruppe (*IT)
```

Für vollständige Datenbanktests muss Docker laufen. `JAVA_VERSION` und
`JAVA_DISTRIBUTION` bleiben die vorhandenen Repository-Variablen für CI.

Details zu Versionen, Jobs, Ablageorten, Rechten, Konflikten und Wiederholungen:
[Artefaktverwaltung](artifact-management.md). Der vereinbarte Teamablauf ist in
[Sourcecode- und Artefaktverwaltung im Team](team-development.md) beschrieben.
