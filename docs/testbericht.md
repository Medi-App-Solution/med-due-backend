# Testergebnisse Authentifizierung – 16.12.2026

## Durchführung

Die Cucumber-Szenarien in `src/test/resources/features/auth.feature` starten die
Anwendung mit Spring Boot auf einem zufälligen Port und senden HTTP-Anfragen
über `HttpClient`. Vor jedem Szenario wird der Testdatenbestand zurückgesetzt.
Die Tests verwenden kein MockMvc.

Ausgeführt in GitHub Actions auf Commit `c3d4313` aus dem gemergten
[PR #31](https://github.com/Medi-App-Solution/med-due-backend/pull/31):
[Integrationstestlauf](https://github.com/Medi-App-Solution/med-due-backend/actions/runs/49758906285).
`AuthCucumberIT`: 2 Tests, 0 Fehler, 0 übersprungen.

| Testfall | Testbeschreibung / Durchführung | Ergebnis |
| --- | --- | --- |
| TF-01 – Registrieren (AK1) | Cucumber sendet `POST /api/auth/register` mit neuer E-Mail-Adresse und Passwort. Erwartet werden HTTP 201 und ein Access-Token. | **Teilweise nachgewiesen:** HTTP 201 und Access-Token erhalten. Ob das Konto dauerhaft gespeichert und das Passwort nur gehasht gespeichert wurde, prüft dieses Cucumber-Szenario nicht. |
| TF-02 – Login (AK1) | Cucumber registriert zuerst ein Konto über HTTP und sendet danach `POST /api/auth/login` mit denselben Zugangsdaten. Erwartet werden HTTP 200 und ein Access-Token. | **Teilweise nachgewiesen:** HTTP 200 und Access-Token erhalten. Ob danach eine Medikamentenliste angezeigt wird, wird durch diesen Backend-Test nicht geprüft. |
| TF-03 – Falsches Passwort (AK2) | Im aktuellen Cucumber-Feature gibt es kein Szenario für ein falsches Passwort; dieser Fall wurde mit Cucumber nicht ausgeführt. | **Nicht nachgewiesen:** Eine Fehlermeldung und das Ausbleiben eines Logins sind damit nicht durch diese Cucumber-Ausführung belegt. |
