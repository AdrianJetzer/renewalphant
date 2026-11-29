#!/usr/bin/env bash
# Nächtliches Backup auf dem Server (Cronjob, siehe docs/betrieb.md).
# Legt mit `sqlite3 .backup` eine konsistente Kopie der Datenbank an, auch während die App schreibt,
# prüft sie und behält die letzten sieben. Der Mac holt sie mit backup-abholen.sh ab.
set -euo pipefail
cd "$(dirname "$0")"

DATENBANK=${DATENBANK:-daten/waechter.db}
ZIEL=${ZIEL:-backup}
BEHALTEN=${BEHALTEN:-7}

# sqlite3 würde eine fehlende Datei stillschweigend als leere Datenbank anlegen.
[ -f "$DATENBANK" ] || { echo "Keine Datenbank unter $DATENBANK." >&2; exit 1; }

mkdir -p "$ZIEL"
stand=$(date -u +%Y-%m-%dT%H%M%SZ)
# Mit Punkt am Anfang und ohne .db am Ende, damit der Mac eine halbfertige Kopie nie abholt.
entstehend="$ZIEL/.waechter-$stand.db.tmp"
trap 'rm -f "$entstehend" "$entstehend-wal" "$entstehend-shm"' EXIT

# .timeout wartet, falls die App gerade eine Schreibsperre hält.
sqlite3 "$DATENBANK" ".timeout 10000" ".backup '$entstehend'"
# Die Kopie erbt den WAL-Modus; ohne ihn bleibt sie eine einzige Datei, auch wenn jemand sie öffnet.
sqlite3 "$entstehend" "PRAGMA journal_mode=DELETE;" >/dev/null
pruefung=$(sqlite3 "$entstehend" "PRAGMA integrity_check;")
[ "$pruefung" = ok ] || { echo "Die Kopie ist beschädigt: $pruefung" >&2; exit 1; }
mv "$entstehend" "$ZIEL/waechter-$stand.db"

# Die Namen sortieren nach Zeit; alles ausser den neuesten $BEHALTEN fällt weg.
find "$ZIEL" -maxdepth 1 -name 'waechter-*.db' | sort -r | tail -n +"$((BEHALTEN + 1))" | while read -r alt; do
    rm -f -- "$alt"
done
echo "Backup angelegt: $ZIEL/waechter-$stand.db"
