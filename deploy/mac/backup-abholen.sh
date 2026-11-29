#!/usr/bin/env bash
# Holt die nächtlichen Backups vom Server auf den Mac (launchd-Job, siehe docs/betrieb.md).
# Holt jede Kopie, die lokal noch fehlt; war der Mac ein paar Tage aus, kommen beim nächsten Lauf alle verpassten.
# Jede Kopie wird vor dem Ablegen geprüft. Lokal bleiben die letzten 30.
#
# Umgebung: WAECHTER_SERVER (z. B. deploy@waechter.example.ch), WAECHTER_BACKUP_PFAD (Standard
# /srv/vertrags-waechter/backup), ZIEL (Standard ~/Backups/vertrags-waechter), BEHALTEN (Standard 30).
set -euo pipefail

SERVER=${WAECHTER_SERVER:?WAECHTER_SERVER fehlt, z. B. deploy@waechter.example.ch}
PFAD=${WAECHTER_BACKUP_PFAD:-/srv/vertrags-waechter/backup}
ZIEL=${ZIEL:-$HOME/Backups/vertrags-waechter}
BEHALTEN=${BEHALTEN:-30}
# BatchMode: Im Hintergrund kann niemand ein Passwort eintippen, also lieber gleich scheitern.
read -ra ssh <<<"${WAECHTER_SSH:-ssh -o BatchMode=yes -o ConnectTimeout=20}"

mkdir -p "$ZIEL"
echo "$(date '+%Y-%m-%d %H:%M:%S') Abholen von $SERVER"

# Nur fertige Kopien mit dem Namen, den backup.sh vergibt; alles andere bleibt unbeachtet.
# Ist der Server nicht erreichbar, soll der Lauf scheitern und nicht „nichts Neues“ melden.
liste=$("${ssh[@]}" "$SERVER" "ls -1 '$PFAD'") || { echo "Der Server ist nicht erreichbar oder $PFAD fehlt." >&2; exit 1; }
kopien=$(grep -E '^waechter-[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{6}Z\.db$' <<<"$liste" || true)

neu=0
gescheitert=0
for kopie in $kopien; do
    [ -e "$ZIEL/$kopie" ] && continue
    unterwegs="$ZIEL/.$kopie.tmp"
    if "${ssh[@]}" "$SERVER" "cat '$PFAD/$kopie'" >"$unterwegs" \
        && [ "$(sqlite3 "$unterwegs" "PRAGMA integrity_check;" 2>&1)" = ok ]; then
        mv "$unterwegs" "$ZIEL/$kopie"
        echo "Abgeholt: $kopie"
        neu=$((neu + 1))
    else
        rm -f "$unterwegs"
        echo "Nicht abgeholt, Übertragung gescheitert oder Kopie beschädigt: $kopie" >&2
        gescheitert=$((gescheitert + 1))
    fi
done

find "$ZIEL" -maxdepth 1 -name 'waechter-*.db' | sort -r | tail -n +"$((BEHALTEN + 1))" | while read -r alt; do
    rm -f -- "$alt"
done

if [ "$neu" -eq 0 ] && [ "$gescheitert" -eq 0 ]; then
    echo "Nichts Neues, alle Kopien sind schon da."
fi
[ "$gescheitert" -eq 0 ]
