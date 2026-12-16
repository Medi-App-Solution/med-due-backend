# Sourcecode- und Artefaktverwaltung im Team – Backend

Kriterium: «Wendet die Sourcecode- und Artefaktverwaltung für eine
anforderungsorientierte Entwicklung im Team an.»

Hier ist beschrieben, wie Anforderungen, Änderungen und Artefakte verbunden
werden sollen. Der Ablauf ist eine Teamvereinbarung. Die tatsächlich durch
Workflows ausgeführten Prüfungen und die belegten PR-Läufe sind unten aufgeführt.

## Von der Anforderung zum Artefakt

1. **Anforderung erfassen:** Im GitHub Issue Problem, gewünschten Nutzen,
   Umfang und Abgrenzung festhalten. Akzeptanzkriterien so formulieren, dass
   sie überprüfbar sind. Für jedes Kriterium einen passenden Test oder
   manuellen Prüfschritt nennen.
2. **Branch erstellen:** Aktuellen Stand von `main` holen. Für eine neue
   Funktion `feature/ISSUE-kurzbeschreibung`, für eine Fehlerkorrektur
   `fix/ISSUE-kurzbeschreibung` verwenden. Keine direkten Commits auf `main`.
3. **Implementieren und committen:** Kleine, verständliche Änderungen und
   Conventional Commits verwenden, zum Beispiel `feat(status): ...` oder
   `fix(status): ...`. Die Issue-Nummer in Commit-Text oder PR-Beschreibung
   ergänzen. Versionsberechnungen richten sich nach dem Branch, nicht nach
   dem Commit-Präfix.
4. **Lokal prüfen:** `python3 -m unittest discover -s scripts/tests -v` und
   `./mvnw verify` ausführen. Docker für die Datenbanktests starten; übersprungene
   Tests sind kein Nachweis für eine erfolgreiche Datenbankprüfung.
5. **Push und Pull Request:** Branch pushen und PR nach `main` öffnen. Anforderung,
   Issue-Link, erfüllte Akzeptanzkriterien, Änderungen, Testnachweise und offene
   Punkte beschreiben. Ein Feature-/fix-Push startet bereits die Release-
   Pipeline; deren Artefakt kann deshalb vor dem Review entstehen.
6. **Review:** Eine andere Person prüft fachliche Kriterien, Code, Modulgrenzen,
   Tests und Dokumentation. Rückmeldungen im Branch umsetzen. Neue Pushes
   aktualisieren den PR und können weitere Versionen erzeugen.
7. **Merge:** Erst nach erfolgreicher Prüfung und Review in `main` übernehmen.
   Der Push auf `main` prüft und baut erneut, veröffentlicht aber keinen weiteren
   Release. Ein Branch-Release bleibt dem damaligen Branch-Commit zugeordnet;
   er ist nicht automatisch der Merge-Commit.
8. **Artefakt zuordnen:** Den tatsächlichen Release-Tag und Pipeline-Link im
   PR oder Issue festhalten. Bei Bedarf zusätzlich Registry-Digest erfassen.
   Bei einem Major-Release taggt ein Maintainer den gewünschten geprüften
   Commit und startet die Pipeline mit dem Tag als Eingabe.

Issues werden durch diese Änderung nicht automatisch geschlossen. Wer den
Ablauf als Agent unterstützt, beachtet zusätzlich [AGENTS.md](../AGENTS.md):
Conventional Commits, keine Commits auf `main`, keine Issues schliessen.

## 4.4 Integrationspraktik

Das Team nutzt Continuous Integration (CI) für Pull Requests nach `main`.
Automatisierte Checks liefern früh Rückmeldung zu Formatierung, Code-Regeln
und Tests. Im Review prüft ein weiteres Teammitglied die Akzeptanzkriterien
und die Änderung im Kontext des Backends. Der separate Release-Workflow
paketiert einen bestimmten Quell-Commit als versioniertes JAR und Container-Image.
So kann das Team einen konkreten Build für die Auslieferungsprüfung auswählen.
Bei Branch-Releases kann die Veröffentlichung bereits vor dem PR-Review erfolgen.
Für die fachliche Freigabe werden deshalb Release-Commit und PR gemeinsam geprüft.

Vor dem Merge erwartet das Team eine Freigabe durch ein weiteres Teammitglied
und erfolgreiche Jobs für den aktuellen PR-Stand.

| PR-Workflow | Erwartete Jobs |
| --- | --- |
| [Lint](../.github/workflows/lint.yml) | **Formatting (Spotless)** und **Code Rules (Checkstyle)** |
| [PR Gate](../.github/workflows/pr-gate.yml) | **Warm up Caches** mit den Release-Skript-Tests, **Unit Tests** und **Integration Tests** |

### PR-Nachweise

| Pull Request | Nachweis |
| --- | --- |
| [#19 – Tests auf `main`](https://github.com/Medi-App-Solution/med-due-backend/pull/19) | Gemergt mit zwei Freigaben ([Review 1](https://github.com/Medi-App-Solution/med-due-backend/pull/19#pullrequestreview-5857176458), [Review 2](https://github.com/Medi-App-Solution/med-due-backend/pull/19#pullrequestreview-5857195001)). GitHub zeigt drei bestandene Checks im [PR-Gate-Lauf](https://github.com/Medi-App-Solution/med-due-backend/actions/runs/43002877314). Der Lint-Nachweis stammt aus PR #21. |
| [#21 – Artefaktverwaltung](https://github.com/Medi-App-Solution/med-due-backend/pull/21) | Gemergt mit erfolgreichen Läufen für [Lint](https://github.com/Medi-App-Solution/med-due-backend/actions/runs/45578851861) und [PR Gate](https://github.com/Medi-App-Solution/med-due-backend/actions/runs/45578851578). Ein Review ist im PR nicht dokumentiert. |

Offen bleibt ein einzelner PR, der sowohl die Freigabe als auch alle heute
erwarteten Jobs belegt.

## Beispiel – fiktiv, kein durchgeführter Release

Annahme: Der höchste stabile Tag ist vor dem Push `v1.3.2`; dazwischen
veröffentlicht kein anderer Lauf eine Version.

| Station | Beispiel |
| --- | --- |
| Anforderung | Die Statusantwort soll die laufende Backend-Version anzeigen. |
| Issue | Fiktives Issue `#123` mit Umfang „Statusantwort und Test“ |
| Akzeptanzkriterien | Antwort enthält die gebaute Version; bestehende Statusfelder bleiben erhalten; ein automatisierter Test prüft das Verhalten. |
| Branch | `feature/123-status-version` |
| Commit | `feat(status): expose backend version` mit `Refs #123` im Commit-Text |
| Pull Request | Verweist auf `#123`, nennt Tests und ordnet sie den Akzeptanzkriterien zu. |
| Feature-Push | Pipeline berechnet `1.4.0` und prüft genau den Push-Commit. |
| Artefakte bei Erfolg | Tag/Release `v1.4.0`, `med-due-backend-1.4.0.jar`, GHCR-Tag `1.4.0` |
| Rückverfolgung | Metadaten enthalten den echten Commit, die Buildnummer und den Link zum Lauf. Diese Werte werden nicht im Beispiel erfunden. |
| Review und Merge | Reviewer kontrolliert Kriterien und Nachweise; `main` wird erneut geprüft, ohne neuen Release. |

Ein weiterer Push auf denselben Feature-Branch kann bereits `1.5.0` erzeugen.
Bei parallelen Änderungen entscheidet der tatsächlich vorliegende höchste Tag
beim Start des serialisierten Laufs über die Version. Eine im Issue geplante
Versionsnummer ist daher erst nach dem erfolgreichen Lauf verbindlich.

## Was ist technisch erzwungen?

| Regel | Umsetzung im Repository |
| --- | --- |
| PR-Prüfung bei PRs nach `main` | `pr-gate.yml`: Release-Skript-Tests, Maven-Abhängigkeiten, Unit- und Integrationstests |
| Prüfungen vor Veröffentlichung | Main-Workflow führt Tests, JAR- und Container-Prüfungen vor Veröffentlichung aus |
| Branchabhängige Versionierung | `scripts/release.py`: Feature → Minor, fix → Patch |
| Manueller Major-Release | Bereits vorhandener Tag, nächste Major-Version, Minor/Patch 0, Build des Tag-Commits |
| Keine automatischen Tag-Releases oder Main-Releases | Auslöser und Bedingungen in `main.yml` |
| Gleiches Release-JAR im Image | Version im JAR prüfen und Container-JAR bytegenau vergleichen |
| Nachvollziehbare Dateipakete | Metadaten und SHA-256-Prüfsummen |
| Konfliktschutz innerhalb der Pipeline | Gemeinsamer Lock, Existenzprüfung, kein Force-Push und kein Ersetzen von Release-Dateien |

Ein fehlgeschlagener PR-Workflow allein verhindert noch keinen Merge. Dazu
muss der Statuscheck als verpflichtend in Repository-Regeln hinterlegt sein.
Auch Conventional Commits und Issue-Verknüpfungen werden derzeit nicht durch
einen Linter geprüft.

## Teamvereinbarungen

- Anforderungen und Akzeptanzkriterien vor der Umsetzung festhalten.
- Branch und PR einer Anforderung zuordnen; Conventional Commits verwenden.
- Keine direkten Änderungen auf `main`; Änderungen über PR und Review übernehmen.
- Release-Artefakte eines Branches erst nach fachlicher Freigabe einsetzen.
- Keine Passwörter oder Tokens einchecken; bestehende Umgebungsvariablen und
  GitHub-Secrets verwenden.
- Versionierte Tags und veröffentlichte Artefakte nicht verändern oder löschen.
  Andere Publisher dürfen den Schutz der Pipeline nicht umgehen.
- Fehlgeschlagene Veröffentlichungen gemeinsam prüfen und wie in der
  [Artefaktdokumentation](artifact-management.md#fehler-und-wiederholungen)
  behandeln.

## Noch zu prüfende oder einzurichtende Repository-Einstellungen

Diese Einstellungen werden nicht durch die YAML-Dateien aktiviert. Ihr
aktueller Zustand wurde hier nicht abgefragt:

| Einstellung | Zweck |
| --- | --- |
| Ruleset für `main` mit verpflichtenden PRs | Direkte Pushes verhindern |
| Verpflichtende Reviews und Umgang mit neuen Commits | Review vor Merge absichern |
| Verpflichtende erfolgreiche PR-Statuschecks | Merge bei fehlgeschlagenen Tests verhindern; die tatsächlichen Check-Namen aus einem Lauf wählen |
| Regeln für `v*`-Tags | Ändern und Löschen begrenzen; beabsichtigtes Erstellen durch Maintainer und Release-Workflow weiterhin erlauben |
| Actions- und Package-Rechte | `GITHUB_TOKEN` muss Tags, Releases und das bestehende GHCR-Package schreiben dürfen |
| Sichtbarkeit, Aufbewahrung und Löschrechte | Zugriff auf Quellcode, Releases, Actions-Dateien und Images festlegen |

## Geeignete Nachweise

Ein reales Issue mit Akzeptanzkriterien, zugehöriger Branch und Commit, ein
verlinkter PR mit tatsächlich erfolgtem Review und Testnachweisen sowie das
zugehörige versionierte Artefakt zeigen die ganze Kette. Der Commit in den
Release-Metadaten muss mit der umgesetzten Änderung übereinstimmen. Branch-
und Tag-Regeln lassen sich nach ihrer Einrichtung zusätzlich durch die
Repository-Einstellungen belegen. Das obige Beispiel ersetzt diese Nachweise
nicht.

Weitere Informationen: [Test-Pipeline](testing-pipeline.md) und
[Artefaktverwaltung und Major-Release](artifact-management.md).
