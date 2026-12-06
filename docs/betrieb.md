# Betrieb

Wie Renewalphant auf dem Server läuft, wie er dort hinkommt und wie die Daten gesichert sind.

```
Push auf main ──► CI: Tests ──► Images nach GHCR (Tag = Commit-SHA) ──► SSH: deploy.sh <sha>

Server
  Caddy des Servers :443 (TLS) ──Netz web──► waechter-caddy
/srv/vertrags-waechter
  waechter-caddy :80 ── renewalphant.2-29-223-205.sslip.io ──► frontend (statisches Bundle)
                                                     └─► /api/* ► backend ── daten/waechter.db (SQLite)
                     ── ntfy.2-29-223-205.sslip.io ─────► ntfy (nur mit Anmeldung)
  Cron 02:30 ── backup.sh ──► backup/waechter-<Zeitpunkt>.db (die letzten 7)

Mac  launchd stündlich ── backup-abholen.sh ──► ~/Backups/vertrags-waechter (die letzten 30)
```

Im Repo liegt alles unter `deploy/`. `deploy/server/` kopiert die Action bei jedem Deploy auf den Server. Die `.env` mit den Geheimnissen liegt nur dort.

## Einmalig einrichten

### Server

Ein kleiner Linux-Server (z. B. Debian oder Ubuntu) mit Docker Engine und dem Compose-Plugin, dazu `sqlite3` für das Backup:

```bash
sudo apt-get install -y sqlite3
```

Gearbeitet wird als Nutzer `deploy`, der in der Gruppe `docker` ist und die UID 1000 hat (`id -u deploy`). Das Backend läuft im Image als UID 1000. Nur so darf der Backup-Cronjob, der als `deploy` läuft, dieselbe Datenbank lesen. Hat `deploy` eine andere UID, ändere die Zeile `USER` in `backend/Dockerfile`.

```bash
sudo mkdir -p /srv/vertrags-waechter/daten /srv/vertrags-waechter/backup && sudo chown -R deploy:deploy /srv/vertrags-waechter
```

### Namen und TLS

Renewalphant läuft auf dem Specrun-Server (Hetzner, `2.29.223.205`). Die Namen kommen von sslip.io, das jeden Namen `<irgendwas>.2-29-223-205.sslip.io` auf diese IP auflöst. Eigene DNS-Einträge braucht es also nicht:

| Name | Zweck |
|---|---|
| `renewalphant.2-29-223-205.sslip.io` | die App (`APP_DOMAIN`) |
| `ntfy.2-29-223-205.sslip.io` | ntfy für Push (`NTFY_DOMAIN`) |

Die Ports 80 und 443 gehören dem Caddy des Servers (`/opt/specrun/caddy`, Docker-Netz `web`). Er holt die Zertifikate bei Let's Encrypt und leitet beide Namen an unseren Caddy weiter, der ohne eigene Ports im selben Netz unter `waechter-caddy` hängt. Dafür bekommt `/opt/specrun/caddy/Caddyfile` einmal von Hand diesen Block, am Ende der Datei:

```
# Renewalphant (deploy/server/ im Repo renewalphant): TLS hier, alles andere in dessen eigenem Caddy.
renewalphant.2-29-223-205.sslip.io, ntfy.2-29-223-205.sslip.io {
	reverse_proxy waechter-caddy:80
}
```

Ein Block mit genauem Namen geht dem Sammelblock `https://` der Läufe vor; die Läufe merken davon nichts. Danach Caddy neu laden:

```bash
cd /opt/specrun/caddy && docker compose exec caddy caddy reload --config /etc/caddy/Caddyfile
```

Bis Renewalphant zum ersten Mal läuft, antworten die beiden Namen mit 502. Heisst das Netz anders als `web`, steht sein Name als `PROXY_NETZ` in der `.env`.

#### Adresse der App ändern

So ist die App am 30.11.2026 von `waechter.2-29-223-205.sslip.io` auf `renewalphant.2-29-223-205.sslip.io` umgezogen. Eine Weiterleitung von der alten Adresse gibt es nicht; sie antwortet danach nicht mehr, auch nicht für Links in schon verschickten Benachrichtigungen. ntfy behält seinen Namen.

1. Im Block oben in `/opt/specrun/caddy/Caddyfile` den alten Namen durch den neuen ersetzen, und zwar in derselben Datei: Das Caddyfile ist als einzelne Datei in den Container eingebunden, und `sed -i` oder ein Editor, der eine neue Datei schreibt, ersetzt sie durch eine neue, die der Container nicht sieht. Danach Caddy neu laden (Befehl oben) und prüfen, dass der Container den neuen Namen kennt. Caddy holt das Zertifikat für den neuen Namen selbst.

   ```bash
   cd /opt/specrun/caddy && sed 's/waechter\.2-29-223-205\.sslip\.io/renewalphant.2-29-223-205.sslip.io/' Caddyfile > /tmp/Caddyfile.neu && cat /tmp/Caddyfile.neu > Caddyfile
   ```

   ```bash
   docker compose exec caddy grep -n renewalphant /etc/caddy/Caddyfile
   ```

   Findet `grep` nichts, sieht der Container noch die alte Datei: `docker compose restart caddy` bindet sie neu ein (die Läufe sind dabei kurz nicht erreichbar).

2. In `/srv/vertrags-waechter/.env` `APP_DOMAIN` auf den neuen Namen setzen. `APP_URL`, auf die Benachrichtigungen verlinken, leitet sich daraus ab.

   ```bash
   sed -i 's/^APP_DOMAIN=.*/APP_DOMAIN=renewalphant.2-29-223-205.sslip.io/' /srv/vertrags-waechter/.env
   ```

3. Den Stack mit der neuen `.env` neu starten:

   ```bash
   cd /srv/vertrags-waechter && docker compose up -d
   ```

4. Prüfen: `curl -sI https://renewalphant.2-29-223-205.sslip.io` antwortet mit 200, und eine Test-Benachrichtigung aus den Einstellungen verlinkt die neue Adresse. Das Session-Cookie gehört zur alten Adresse, also einmal neu anmelden; der Eintrag in der Authenticator-App bleibt gültig.

### E-Mail über Brevo

Für sslip.io lassen sich keine DNS-Einträge setzen, also auch kein SPF und kein DKIM. Für den Anfang verifizierst du in Brevo unter *Senders, Domains & Dedicated IPs → Senders* eine einzelne Absenderadresse, die dir gehört, und nimmst sie als `SMTP_ABSENDER`. Das geht, aber die Mails landen eher im Spam. Weiter mit Schritt 3.

Mit einer eigenen Domain geht es so:

1. In Brevo unter *Senders, Domains & Dedicated IPs → Domains* die Absenderdomain hinzufügen, z. B. `example.ch`.
2. Die DNS-Einträge eintragen, die Brevo dort anzeigt, und in Brevo prüfen lassen:
   - **SPF**: Gibt es auf der Domain schon einen TXT-Eintrag `v=spf1 …`, ergänzt du dort `include:spf.brevo.com`. Ein zweiter SPF-Eintrag ist ungültig.
   - **DKIM**: Den Eintrag `brevo1._domainkey` (bzw. den, den Brevo anzeigt) genau so übernehmen.
   - **DMARC**: TXT-Eintrag `_dmarc` mit `v=DMARC1; p=quarantine; rua=mailto:ich@example.ch`. Wer vorsichtig anfangen will, nimmt zuerst `p=none` und wechselt, sobald die Berichte sauber sind.
   - Den Code für die Bestätigung der Domain (`brevo-code:…`) eintragen, falls Brevo ihn verlangt.
3. Unter *SMTP & API → SMTP* steht der SMTP-Login (`SMTP_BENUTZER`). Dort legst du auch einen SMTP-Schlüssel an (`SMTP_PASSWORT`).
4. `SMTP_ABSENDER` ist eine Adresse auf der bestätigten Domain, z. B. `waechter@example.ch`. Nur die nackte Adresse: keine spitzen Klammern, keine Anführungszeichen, kein Name davor (den Namen „Renewalphant“ setzt das Backend selbst). Sonst antwortet Brevo mit `501 5.5.2 Was expecting MAIL arg syntax of FROM:<address>`.
5. Brevo nimmt SMTP-Verbindungen nur von freigegebenen IP-Adressen an. Unter *Security → Authorized IPs* die ausgehende Adresse des Servers eintragen (bei IPv6 auch diese). Welche das ist, zeigt auf dem Server `curl -4 -s https://ifconfig.me; echo; curl -6 -s --max-time 5 https://ifconfig.me; echo`. Fehlt die Freigabe, antwortet Brevo mit `525 5.7.1 Unauthorized IP address`; meist schickt Brevo dann auch eine Mail mit einem Link, über den man die Adresse direkt freigibt. Die IP-Sperre ganz abzuschalten ist keine gute Idee: Dann kann jeder mit dem SMTP-Schlüssel von überall Mails verschicken.

Ob es funktioniert, zeigt nach dem ersten Deploy der Knopf „Test-E-Mail senden“ in den Einstellungen. Nach einer Änderung in der `.env` braucht es `docker compose up -d`, nach einer Freigabe in Brevo nicht.

### `.env` auf dem Server

```bash
cp /srv/vertrags-waechter/env.example /srv/vertrags-waechter/.env && chmod 600 /srv/vertrags-waechter/.env
```

`env.example` kommt mit dem ersten Deploy auf den Server. Wer vorher einrichtet, kopiert die Datei aus dem Repo.

| Variable | Inhalt |
|---|---|
| `APP_DOMAIN`, `NTFY_DOMAIN` | die beiden Namen von oben |
| `PROXY_NETZ` | Docker-Netz des Caddy auf dem Server, Standard `web` |
| `WAECHTER_REGISTRY` | `ghcr.io/<github-name in kleinbuchstaben>` |
| `WAECHTER_TAG`, `WAECHTER_TAG_VORHER` | setzt `deploy.sh`, nicht von Hand |
| `PASSWORT_HASH` | Argon2id-Hash des Passworts, **in einfachen Anführungszeichen** (sonst löst compose die `$` auf) |
| `SMTP_HOST`, `SMTP_PORT` | `smtp-relay.brevo.com`, `587` |
| `SMTP_BENUTZER`, `SMTP_PASSWORT`, `SMTP_ABSENDER` | aus Brevo, siehe oben |
| `NTFY_TOKEN` | Token des ntfy-Nutzers `waechter`, siehe unten |

Den Passwort-Hash erzeugst du z. B. so (das Passwort landet nicht in der Shell-History):

```bash
read -rs PW && printf %s "$PW" | docker run --rm -i python:3.13-slim sh -c 'pip -q install argon2-cffi >/dev/null 2>&1 && python -c "import sys,argon2; print(argon2.PasswordHasher().hash(sys.stdin.read()))"'; unset PW
```

### GitHub

Unter *Settings → Secrets and variables → Actions* im Repo:

| Art | Name | Inhalt |
|---|---|---|
| Secret | `DEPLOY_SSH_KEY` | privater Schlüssel, nur für den Deploy |
| Variable | `DEPLOY_HOST` | Name oder IP des Servers |
| Variable | `DEPLOY_USER` | `deploy` |
| Variable | `DEPLOY_KNOWN_HOSTS` | Ausgabe von `ssh-keyscan -t ed25519 <server>`, einmal geprüft |
| Variable | `DEPLOY_PFAD` | optional, Standard `/srv/vertrags-waechter` |
| Variable | `DEPLOY_PLATTFORM` | optional, `linux/arm64` für einen ARM-Server (gebaut auf einem ARM-Runner), Standard `linux/amd64` |

Den Schlüssel legst du auf dem Mac an und hinterlegst seinen öffentlichen Teil auf dem Server:

```bash
ssh-keygen -t ed25519 -N '' -C 'github-deploy vertrags-waechter' -f ~/.ssh/vertrags-waechter-deploy
```

```bash
ssh-copy-id -i ~/.ssh/vertrags-waechter-deploy.pub deploy@2.29.223.205
```

Danach kommt der Inhalt von `~/.ssh/vertrags-waechter-deploy` ins Secret `DEPLOY_SSH_KEY`. Die Datei löschst du anschliessend auf dem Mac.

Solange `DEPLOY_HOST` fehlt, baut die Action nur die Images und deployt nicht.

Die Images sind privat, wenn das Repo privat ist. Die Action meldet den Server für jeden Deploy mit ihrem kurzlebigen Token bei GHCR an und danach wieder ab. Für einen Rollback liegt das vorherige Image noch lokal auf dem Server.

### Erster Start

Nach dem ersten erfolgreichen Deploy fehlen noch zwei Dinge.

**TOTP einrichten** (ADR-0003). Der Befehl zeigt einen QR-Code für die Authenticator-App:

```bash
cd /srv/vertrags-waechter && docker compose exec backend waechter setup-totp
```

Derselbe Befehl richtet ein neues TOTP-Geheimnis ein, wenn das Handy verloren geht. Danach sind alle Sessions beendet.

**ntfy-Zugang.** Das Backend schreibt als `waechter`, das Handy liest als `handy`:

```bash
cd /srv/vertrags-waechter
docker compose exec ntfy ntfy user add waechter
docker compose exec ntfy ntfy access waechter waechter-anna write-only
docker compose exec ntfy ntfy token add waechter
docker compose exec ntfy ntfy user add handy
docker compose exec ntfy ntfy access handy waechter-anna read-only
```

- Das Topic (hier `waechter-anna`) trägst du in der App unter Einstellungen → Empfänger ein.
- Der Token kommt als `NTFY_TOKEN` in die `.env`. Danach `docker compose up -d backend`.
- In der ntfy-App auf dem Handy fügst du den Server `https://ntfy.2-29-223-205.sslip.io` hinzu, meldest dich als `handy` an und abonnierst das Topic.

**Backup-Cronjob** im Crontab von `deploy` (`crontab -e`):

```
30 2 * * * /srv/vertrags-waechter/backup.sh >>/srv/vertrags-waechter/backup.log 2>&1
```

## Deploy

Jeder Push auf `main` läuft durch die CI. Sind Backend-Tests, Contract-Tests, Frontend-Build und die Tests der Betriebsskripte grün, geht es so weiter:

1. Die Action baut die Images `vertrags-waechter-backend` und `vertrags-waechter-frontend` und pusht sie mit dem Commit-SHA als Tag nach GHCR. Einen Tag `latest` gibt es nicht.
2. Sie kopiert `deploy/server/` auf den Server und ruft dort `./deploy.sh <sha>` auf. Das Skript:
   - führt mit dem neuen Tag `docker compose pull` und `docker compose up -d --wait` aus;
   - setzt erst danach, wenn alle Healthchecks grün sind, `WAECHTER_TAG` in der `.env` und merkt sich den bisherigen Tag als `WAECHTER_TAG_VORHER`. In der `.env` steht so immer ein Stand, der sauber lief;
   - räumt alte Images auf, behält aber den aktuellen und den vorherigen Stand.

Migrationen laufen beim Start des Backends (Flyway). Damit ein Rollback möglich bleibt, müssen sie abwärtskompatibel sein: Spalten hinzufügen ist erlaubt, Spalten löschen oder umbenennen erst ein Release später.

Werden die Healthchecks nicht grün, schlägt der Deploy fehl. Die Action ist dann rot und nennt den Befehl für den Rollback. Ist ein Push schon überholt, wenn seine Images fertig sind, deployt die Action ihn nicht mehr. So überschreibt nie ein älterer Stand einen neueren.

## Rollback

Auf dem Server:

```bash
cd /srv/vertrags-waechter && ./deploy.sh "$(sed -n 's/^WAECHTER_TAG_VORHER=//p' .env)"
```

Das ist ein normaler Deploy mit dem vorherigen Tag. Danach steht der zurückgerollte Stand in `WAECHTER_TAG_VORHER`, derselbe Befehl springt also wieder vor. Für jeden älteren Stand gibst du dessen Commit-SHA direkt an. Liegt das Image nicht mehr auf dem Server, vorher `docker login ghcr.io` mit einem Token mit `read:packages` ausführen.

Der nächste Push auf `main` deployt wieder automatisch. Einen kaputten Stand behebst du also mit einem Revert auf `main`.

## Backup

**Auf dem Server** legt `backup.sh` jede Nacht mit `sqlite3 .backup` eine konsistente Kopie an, auch während die App läuft. Das Skript prüft die Kopie mit `PRAGMA integrity_check` und legt sie als `backup/waechter-<Zeitpunkt in UTC>.db` ab. Es behält die letzten sieben. Eine Kopie, die gerade entsteht, heisst `.waechter-….db.tmp` und wird nie abgeholt.

**Auf dem Mac** holt `backup-abholen.sh` jede Kopie, die lokal noch fehlt. Es prüft sie und legt sie unter `~/Backups/vertrags-waechter/` ab. Dort bleiben die letzten 30. Der launchd-Job läuft beim Anmelden und danach stündlich. War der Mac ein paar Tage aus, holt der nächste Lauf alle verpassten Kopien, solange sie noch auf dem Server liegen (sieben Nächte).

Einrichten (`__BENUTZER__` ist dein Name auf dem Mac, `waechter-server` der Eintrag in `~/.ssh/config` unten):

```bash
ssh-keygen -t ed25519 -N '' -C 'backup vertrags-waechter' -f ~/.ssh/vertrags-waechter-backup
```

```bash
ssh-copy-id -i ~/.ssh/vertrags-waechter-backup.pub deploy@2.29.223.205
```

In `~/.ssh/config` (ein eigener Name, damit andere Logins auf denselben Server ihren Schlüssel behalten):

```
Host waechter-server
  HostName 2.29.223.205
  User deploy
  IdentityFile ~/.ssh/vertrags-waechter-backup
  IdentitiesOnly yes
```

Ein einziges `ssh waechter-server true` bestätigt den Host-Schlüssel. Danach:

```bash
mkdir -p ~/.local/bin && install -m 755 deploy/mac/backup-abholen.sh ~/.local/bin/vertrags-waechter-backup-abholen
```

```bash
sed -e "s/__BENUTZER__/$USER/g" -e 's/__SERVER__/waechter-server/' deploy/mac/ch.waechter.backup-abholen.plist > ~/Library/LaunchAgents/ch.waechter.backup-abholen.plist
```

```bash
launchctl bootstrap "gui/$(id -u)" ~/Library/LaunchAgents/ch.waechter.backup-abholen.plist
```

Das Skript liegt bewusst unter `~/.local/bin` und nicht im Repo unter `~/Documents`: Auf `~/Documents` dürfen launchd-Jobs ohne Freigabe nicht zugreifen. Was der Job tut, steht in `~/Library/Logs/vertrags-waechter-backup.log`. Sofort ausführen:

```bash
launchctl kickstart "gui/$(id -u)/ch.waechter.backup-abholen"
```

## Restore

1. Die gewünschte Kopie wählen, z. B. die neueste auf dem Mac: `ls ~/Backups/vertrags-waechter | tail -n 1`.
2. Auf den Server bringen und dort einsetzen, während das Backend steht:

```bash
scp ~/Backups/vertrags-waechter/waechter-2026-11-28T023000Z.db waechter-server:/srv/vertrags-waechter/restore.db
```

```bash
cd /srv/vertrags-waechter && docker compose stop backend \
  && mkdir -p daten/vor-restore && mv daten/waechter.db* daten/vor-restore/ \
  && sqlite3 restore.db "PRAGMA integrity_check;" | grep -qx ok \
  && mv restore.db daten/waechter.db \
  && docker compose start backend
```

Der bisherige Stand liegt danach unter `daten/vor-restore/`. Ist alles in Ordnung, kannst du ihn löschen. Eine Kopie von einem älteren Stand bringt Flyway beim Start auf den aktuellen Stand der Migrationen. Das TOTP-Geheimnis steckt in der Datenbank und kommt mit zurück. Sessions, die nach dem Backup entstanden sind, gelten nicht mehr.
