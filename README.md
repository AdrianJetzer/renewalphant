# Renewalphant

**Ein selbst gehosteter Wächter für Kündigungsfristen und laufende Kosten.** Renewalphant weiss, bis wann sich jeder deiner Verträge kündigen lässt, warnt dich, bevor sich ein Vertrag stillschweigend verlängert, und zeigt, was deine Subscriptions und Verträge im Monat kosten. Alles an einem Ort, für eine Person.

![Startseite von Renewalphant mit Beispieldaten](docs/bilder/startseite.png)

Die Fachbegriffe wie *Kündigungsstichtag*, *Laufzeitende* oder *Subscription* sind im [Glossar](GLOSSARY.md) erklärt.

## Was es kann

- **Fristen:** Für jeden Vertrag berechnet Renewalphant aus Vertragsbeginn, Laufzeit, Kündigungsfrist und Verlängerungsperiode den nächsten Kündigungsstichtag (den letzten Tag, an dem die Kündigung beim Anbieter sein muss) und das Laufzeitende. Die Startseite beginnt mit der dringendsten Frist.
- **Zeitstrahl:** Er zeigt, was in den nächsten 1, 4 oder 12 Monaten ansteht: Fristen, Laufzeitenden und die nächste Zahlung jeder Subscription. Was weiter weg liegt, steht unter „Später“. So fällt kein Vertrag aus dem Blick.
- **Kosten:** Monats- und Jahreskosten in CHF, aufgeteilt in Subscriptions und Laufzeitverträge. Verträge in EUR oder USD werden mit festen Kursen umgerechnet, die du selbst festlegst.
- **Benachrichtigungen:** Erinnerungen vor einer Frist per E-Mail und/oder Push ([ntfy](https://ntfy.sh)), mit Vorlaufzeiten nach deiner Wahl.
- **Kündigungsschreiben:** Ein versandfertiges Kündigungsschreiben als PDF oder Text, an den Anbieter gerichtet und auf den richtigen Termin datiert.
- **Anmeldung:** Ein Nutzer, Passwort plus TOTP-Code aus einer Authenticator-App.

## Technik

- **API zuerst:** Die HTTP-API ist in [`api/openapi.yaml`](api/openapi.yaml) beschrieben. Das Frontend erzeugt seine Typen daraus, und die Tests prüfen jede Antwort des Backends dagegen ([ADR-0001](docs/adr/0001-openapi-first.md)).
- **Backend:** Kotlin, Ktor, Exposed und Flyway auf SQLite ([ADR-0002](docs/adr/0002-sqlite.md)), aufgeteilt in `fachschicht` (die fachlichen Regeln), `persistenz`, `benachrichtigung` und `http`.
- **Frontend:** React, Vite, TanStack Router und Query, Tailwind CSS.
- **Betrieb:** Docker Compose hinter Caddy. GitHub Actions deployt bei jedem Push auf `main`, und jede Nacht wird die SQLite-Datenbank gesichert.

Der Code verwendet bewusst die deutsche Fachsprache aus dem Glossar ([ADR-0004](docs/adr/0004-deutsche-fachsprache-im-code.md)).

## Lokal starten

Du brauchst JDK 21 und Node.js 24.

1. Einen Argon2id-Hash für dein Passwort erzeugen und exportieren. Der Befehl dafür steht in [`docs/betrieb.md`](docs/betrieb.md) im Abschnitt *`.env` auf dem Server*.

   ```bash
   export PASSWORT_HASH='$argon2id$v=19$m=…'
   ```

2. Einmal das TOTP-Geheimnis einrichten und in der Authenticator-App erfassen:

   ```bash
   cd backend && ./gradlew :http:run --args=setup-totp
   ```

3. Das Backend starten (Port 8080, Datenbank unter `backend/http/daten/`):

   ```bash
   cd backend && ./gradlew :http:run
   ```

4. In einem zweiten Terminal das Frontend starten und http://localhost:5173 öffnen:

   ```bash
   npm --prefix frontend install && npm --prefix frontend run dev
   ```

## Tests

```bash
cd backend && ./gradlew test
```

```bash
npm --prefix frontend run build
```

```bash
bash deploy/test/betrieb-test.sh
```

Die Backend-Tests starten die echte Ktor-App im Prozess, mit einer frischen SQLite-Datei pro Test, und prüfen jede Antwort gegen die OpenAPI-Spezifikation. Der Frontend-Build erzeugt die Typen und prüft sie. Der letzte Befehl testet die Skripte für Deploy und Backup.

## Betrieb

Wie der Server eingerichtet ist, wie Deploy und Backup funktionieren und wie man eine Sicherung zurückspielt: [`docs/betrieb.md`](docs/betrieb.md).

## Weiterlesen

- [`GLOSSARY.md`](GLOSSARY.md): die Fachsprache
- [`docs/adr/`](docs/adr/): die Architekturentscheide
- [`docs/design/startseite.md`](docs/design/startseite.md): die Gestaltung der Startseite
