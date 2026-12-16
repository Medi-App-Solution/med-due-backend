# Manuelle E2E-/Black-Box-Testergebnisse

Die drei Testfälle wurden manuell Ende-zu-Ende mit der Med-Due-App auf einem
Handy ausgeführt. Die App wurde aus Nutzersicht bedient und anhand der sichtbaren
Ein- und Ausgaben geprüft.

| Testfall | Durchführung | Ergebnis |
| --- | --- | --- |
| TF-01 – Registrieren (AK1) | Neue E-Mail-Adresse und Passwort in der App eingeben und Konto registrieren. | **Bestanden:** Das Konto wurde erstellt und war anschliessend für den Login nutzbar. Ob das Passwort ausschliesslich als Hash gespeichert wurde, ist mit dem Handytest nicht verifizierbar. |
| TF-02 – Login (AK1) | Mit dem registrierten Konto anmelden. | **Bestanden:** Der Login war erfolgreich und die Liste wurde angezeigt. |
| TF-03 – Falsches Passwort (AK2) | Mit der registrierten E-Mail-Adresse und einem falschen Passwort anmelden. | **Bestanden:** Eine Fehlermeldung wurde angezeigt; der Login wurde nicht durchgeführt. |
