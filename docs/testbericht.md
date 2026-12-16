# Testbericht – Stand 16.12.2026

## Bewertung zur Abgabe

Dieser Bericht dokumentiert den geprüften Testbestand und die tatsächlich
ausgeführten Schritte. Die Tests sind vorhanden beziehungsweise teilweise in
der CI konfiguriert; ein erfolgreicher vollständiger Testlauf ist mit den
vorliegenden Nachweisen nicht belegt. Der Bericht ist daher kein Nachweis,
dass alle geplanten Tests bestanden wurden.

## Backend

| Test / Bereich | Vorhandener Nachweis | Ergebnis dieser Prüfung |
| --- | --- | --- |
| Authentifizierung | `src/test/java/com/medapp/backend/auth/AuthControllerTests.java` prüft unter anderem Registrierung, Login, ungültige Eingaben und geschützte Endpunkte mit Spring MockMvc. | Nicht ausgeführt. Die Tests prüfen zusätzlich direkt den Datenbankzustand und verwenden einen gemockten Google-ID-Token-Verifier; sie sind daher API-nahe Integrationstests, kein durchgehend reiner Black-Box-Test. |
| HTTP-Endpunkt | `src/test/java/com/medapp/backend/status/StatusControllerIT.java` startet die Anwendung auf einem zufälligen Port und ruft `/api/v1/info` über HTTP ab. | Ausführung versucht, aber vor dem Start der Tests beim Kompilieren abgebrochen. Der Test deckt nur den Info-Endpunkt ab. |
| Datenbankmigrationen | `src/test/java/com/medapp/backend/DatabaseMigrationTests.java` prüft Migrationen und Seed-Daten mit PostgreSQL via Testcontainers. | Nicht ausgeführt. Ein erreichbarer Docker-Daemon wird für diesen Test benötigt. |

Der ausgeführte Befehl für den HTTP-Test war:

```bash
./mvnw -q -DskipUTs -Dit.test=StatusControllerIT verify
```

Der Build brach im `maven-compiler-plugin` mit
`ExceptionInInitializerError: com.sun.tools.javac.tree.EndPosTable` ab.
Die Umgebung verwendete Java 27.0.1.1; das Repository gibt Java 25 vor.
Damit wurden keine Testfälle ausgeführt. Das ist ein blockierter Testlauf und
kein festgestellter Fehler im getesteten Anwendungsverhalten.

## Mobile-App

- `integration_test/demo_test.dart` enthält einen schmalen Integrationstest,
  der den App-Start und den Splashscreen prüft. Der Workflow
  `.github/workflows/flutter-tests.yml` ist für die Ausführung der
  Integrationstests in Chrome im Headless-Modus konfiguriert. Ein erfolgreicher
  Lauf ist hier nicht nachgewiesen.
- `test/widget_test.dart` bildet einen UI-Ablauf mit Demo-Login, leerem Vorrat,
  Einstellungen und Abmelden ab. Das ist ein Widget-Test und kein vollständiger
  Browser-/Geräte-E2E-Test.
- Der Demo-Modus speichert den Zustand nicht dauerhaft; der Vorrat ist noch ein
  leeres Feature. Ein Ende-zu-Ende-Nachweis für echte Medikamentendaten,
  Erinnerungen oder den Zusammenschluss von Mobile-App und Backend liegt damit
  nicht vor.

Die genannten Flutter-Tests wurden im Rahmen dieser Prüfung nicht ausgeführt.

## Testkonzept und Abnahmedokumentation

`med-due-documentation/testkonzept.md` beschreibt Black-Box-Tests, geplante
Testfälle, Akzeptanzkriterien und die vorgesehene Ergebnisdokumentation.
Im geprüften Dokumentationsbestand lagen jedoch keine ausgefüllten
Testprotokolle oder aufgezeichneten Testergebnisse vor. Das Konzept belegt
den geplanten Ansatz, nicht die Durchführung oder das Bestehen der Tests.

## Offene Nachweise

Für eine vollständige Abgabe müssen die vorgesehenen Unit-, Integrations- und
End-to-End-Tests in einer passenden Testumgebung ausgeführt werden. Dazu gehören
mindestens ein Backend-Lauf mit der im Repository angegebenen Java-Version,
die Datenbanktests mit Docker sowie die Flutter-Tests aus dem Testplan. Für
jeden Lauf sollten Commit, Umgebung, Befehl beziehungsweise CI-Job,
Testergebnis und allfällige Fehler samt Meldung festgehalten werden. Bis diese
Läufe vorliegen, sind die oben als „Nicht ausgeführt“ oder „Ausführung versucht“
markierten Punkte offen.
