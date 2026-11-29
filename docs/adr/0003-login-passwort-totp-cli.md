# Login mit Passwort und TOTP, eingerichtet per CLI, ohne Wiederherstellungscodes

Die App ist öffentlich erreichbar und hat genau einen Nutzer. Sie schützt sich selbst mit einem einzigen Passwort, dessen Hash als Umgebungsvariable gesetzt ist, und einem zweiten Faktor über eine Authenticator-App (TOTP). Nach dem Login gibt es ein Session-Cookie, das 30 Tage gilt (`HttpOnly`, `Secure`, `SameSite=Strict`). Ein gemeinsamer Schutz gegen massenhaftes Raten deckt Passwort und Code ab. Eingerichtet wird das TOTP-Geheimnis über einen CLI-Befehl auf dem Server, der den QR-Code im Terminal zeigt. Geht das Handy verloren, führt man denselben Befehl per SSH erneut aus. Bewusst weggelassen sind Wiederherstellungscodes, ein Einrichtungsablauf in der Oberfläche und „Gerät merken“: Wer SSH-Zugang zum Server hat, ist ohnehin der Besitzer, und jeder dieser Abläufe wäre zusätzlicher Sicherheitscode und eine zusätzliche Angriffsfläche.

## Considered Options

- **Basic Auth über Caddy**: Kein Code in der App, dafür das Passwortfenster des Browsers und kein Logout.
- **Nur über VPN erreichbar**: Am sichersten, aber jedes Gerät, auch das Handy für ntfy, müsste im VPN sein.
- **Authelia oder Authentik**: Für eine einzelne App mit einem Nutzer zu viel.

## Consequences

- 2FA lässt sich über die Weboberfläche weder abschalten noch neu einrichten.
- Die OpenAPI-Spec enthält nur `POST /session` (Passwort und Code) und `DELETE /session`.
