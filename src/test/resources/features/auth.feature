# language: de
Funktionalität: Authentifizierung

  Szenario: Benutzer registriert sich
    Angenommen ich verwende die Zugangsdaten "alice@example.com" und "secret-password"
    Wenn ich mich registriere
    Dann ich erhalte HTTP-Status 201 und einen Zugriffstoken

  Szenario: Registrierter Benutzer meldet sich an
    Angenommen ein Benutzer mit den Zugangsdaten "bob@example.com" und "secret-password" registriert ist
    Wenn ich mich anmelde
    Dann ich erhalte HTTP-Status 200 und einen Zugriffstoken
