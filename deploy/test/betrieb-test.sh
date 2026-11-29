#!/usr/bin/env bash
# Tests für die Betriebsskripte: nächtliches Backup auf dem Server, Abholen auf dem Mac, Deploy und Rollback.
# Laufen gegen echte SQLite-Dateien in einem temporären Verzeichnis; ssh und docker sind durch Attrappen ersetzt.
# Aufruf: deploy/test/betrieb-test.sh
set -uo pipefail

DEPLOY=$(cd "$(dirname "$0")/.." && pwd)
fehlgeschlagen=0
bestanden=0

fehler() { echo "    $*" >&2; return 1; }
gleich() { [ "$1" = "$2" ] || fehler "erwartet: $2" "erhalten: $1"; }

# Eine Datenbank im WAL-Modus mit den gegebenen Verträgen.
datenbank() {
    local pfad=$1; shift
    sqlite3 "$pfad" "PRAGMA journal_mode=WAL;" "CREATE TABLE vertrag(name TEXT);" >/dev/null
    for name in "$@"; do sqlite3 "$pfad" "INSERT INTO vertrag VALUES('$name');"; done
}
# Eine fertige Kopie, wie backup.sh sie ablegt: eine einzige Datei ohne WAL.
kopie() {
    local pfad=$1; shift
    sqlite3 "$pfad" "CREATE TABLE vertrag(name TEXT);"
    for name in "$@"; do sqlite3 "$pfad" "INSERT INTO vertrag VALUES('$name');"; done
}
vertraege() { sqlite3 "$1" "SELECT group_concat(name, ',') FROM (SELECT name FROM vertrag ORDER BY rowid);"; }
dateien() { (cd "$1" && ls -1A | tr '\n' ' ' | sed 's/ $//'); }

# --- Backup auf dem Server --------------------------------------------------

test_das_backup_ist_eine_vollstaendige_kopie_der_datenbank() {
    datenbank "$T/waechter.db" Fitnesspark Hausrat
    DATENBANK="$T/waechter.db" ZIEL="$T/backup" "$DEPLOY/server/backup.sh" || return 1

    local kopien=("$T"/backup/waechter-*.db)
    gleich "${#kopien[@]}" 1 || return 1
    vertraege "${kopien[0]}" >/dev/null # Öffnen darf keine -wal/-shm daneben anlegen: die Kopie ist eine einzige Datei.
    gleich "$(dateien "$T/backup")" "$(basename "${kopien[0]}")" || return 1
    gleich "$(vertraege "${kopien[0]}")" "Fitnesspark,Hausrat" || return 1
    [[ $(basename "${kopien[0]}") =~ ^waechter-[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{6}Z\.db$ ]] || fehler "Name: ${kopien[0]}"
}

test_das_backup_behaelt_die_letzten_sieben_naechte() {
    datenbank "$T/waechter.db" Fitnesspark
    mkdir "$T/backup"
    for tag in 01 02 03 04 05 06 07 08; do kopie "$T/backup/waechter-2026-11-${tag}T020000Z.db" alt; done

    DATENBANK="$T/waechter.db" ZIEL="$T/backup" "$DEPLOY/server/backup.sh" || return 1

    local uebrig; uebrig=$(dateien "$T/backup")
    gleich "$(echo "$uebrig" | wc -w | tr -d ' ')" 7 || return 1
    [[ $uebrig == waechter-2026-11-03T020000Z.db* ]] || fehler "älteste übrige Kopie: $uebrig"
}

test_ohne_datenbank_scheitert_das_backup_ohne_eine_leere_kopie_anzulegen() {
    if DATENBANK="$T/fehlt.db" ZIEL="$T/backup" "$DEPLOY/server/backup.sh" 2>/dev/null; then fehler "kein Fehler"; return 1; fi
    [ ! -e "$T/fehlt.db" ] || fehler "leere Datenbank angelegt" || return 1
    gleich "$(dateien "$T/backup" 2>/dev/null)" ""
}

# --- Abholen auf dem Mac -----------------------------------------------------

# Attrappe für ssh: ignoriert den Server und führt den Befehl lokal aus.
ssh_attrappe() {
    cat >"$T/ssh" <<'EOF'
#!/usr/bin/env bash
shift # Server
exec sh -c "$*"
EOF
    chmod +x "$T/ssh"
}

abholen() {
    WAECHTER_SERVER=deploy@waechter.test WAECHTER_BACKUP_PFAD="$T/server" WAECHTER_SSH="$T/ssh" \
        ZIEL="$T/mac" "$DEPLOY/mac/backup-abholen.sh"
}

test_der_mac_holt_jede_kopie_die_ihm_fehlt_und_beim_zweiten_mal_keine() {
    ssh_attrappe
    mkdir -p "$T/server" "$T/mac"
    kopie "$T/server/waechter-2026-11-26T020000Z.db" eins
    kopie "$T/server/waechter-2026-11-27T020000Z.db" eins zwei
    kopie "$T/server/waechter-2026-11-28T020000Z.db" eins zwei drei
    cp "$T/server/waechter-2026-11-26T020000Z.db" "$T/mac/"
    : >"$T/server/.waechter-2026-11-29T020000Z.db.tmp" # ein Backup, das gerade entsteht

    abholen >/dev/null || return 1
    gleich "$(dateien "$T/mac")" "waechter-2026-11-26T020000Z.db waechter-2026-11-27T020000Z.db waechter-2026-11-28T020000Z.db" || return 1
    gleich "$(vertraege "$T/mac/waechter-2026-11-28T020000Z.db")" "eins,zwei,drei" || return 1

    local ausgabe; ausgabe=$(abholen | tail -n 1) || return 1
    gleich "$ausgabe" "Nichts Neues, alle Kopien sind schon da."
}

test_der_mac_behaelt_die_letzten_dreissig_kopien() {
    ssh_attrappe
    mkdir -p "$T/server" "$T/mac"
    for tag in $(seq -w 1 31); do kopie "$T/mac/waechter-2026-10-${tag}T020000Z.db" alt; done
    kopie "$T/server/waechter-2026-11-01T020000Z.db" neu

    abholen >/dev/null || return 1

    local uebrig; uebrig=$(dateien "$T/mac")
    gleich "$(echo "$uebrig" | wc -w | tr -d ' ')" 30 || return 1
    [[ $uebrig == waechter-2026-10-03T020000Z.db* ]] || fehler "älteste übrige Kopie: $uebrig" || return 1
    [[ $uebrig == *waechter-2026-11-01T020000Z.db ]] || fehler "neueste fehlt: $uebrig"
}

test_ist_der_server_nicht_erreichbar_scheitert_das_abholen() {
    printf '#!/usr/bin/env bash\necho "ssh: connect to host waechter.test port 22: Connection refused" >&2\nexit 255\n' >"$T/ssh"
    chmod +x "$T/ssh"
    mkdir -p "$T/server"

    local ausgabe
    if ausgabe=$(abholen 2>&1); then fehler "kein Fehler: $ausgabe"; return 1; fi
    [[ $ausgabe != *"Nichts Neues"* ]] || fehler "meldet Erfolg: $ausgabe"
}

test_eine_beschaedigte_kopie_wird_nicht_abgelegt_die_anderen_schon() {
    ssh_attrappe
    mkdir -p "$T/server" "$T/mac"
    echo "kein SQLite" >"$T/server/waechter-2026-11-27T020000Z.db"
    kopie "$T/server/waechter-2026-11-28T020000Z.db" eins

    if abholen >/dev/null 2>&1; then fehler "kein Fehler"; return 1; fi
    gleich "$(dateien "$T/mac")" "waechter-2026-11-28T020000Z.db"
}

# --- Deploy und Rollback -----------------------------------------------------

# Attrappe für docker: schreibt jeden Aufruf mit und kennt drei Images je Teil.
docker_attrappe() {
    mkdir -p "$T/bin"
    cat >"$T/bin/docker" <<'EOF'
#!/usr/bin/env bash
echo "docker $* [WAECHTER_TAG=${WAECHTER_TAG:-}]" >>"$AUFRUFE"
if [ "$1 $2" = "image ls" ]; then
    for tag in aaaaaaa bbbbbbb ccccccc; do
        echo "ghcr.io/anna/vertrags-waechter-backend:$tag"
        echo "ghcr.io/anna/vertrags-waechter-frontend:$tag"
    done
    echo "caddy:2.11.9-alpine"
fi
exit "${DOCKER_EXIT:-0}"
EOF
    chmod +x "$T/bin/docker"
    mkdir "$T/server"
    cp "$DEPLOY/server/deploy.sh" "$T/server/"
    printf 'WAECHTER_REGISTRY=ghcr.io/anna\nWAECHTER_TAG=aaaaaaa\nAPP_DOMAIN=waechter.test\n' >"$T/server/.env"
}

deployen() { PATH="$T/bin:$PATH" AUFRUFE="$T/aufrufe" "$T/server/deploy.sh" "$@"; }
env_wert() { sed -n "s/^$1=//p" "$T/server/.env"; }

test_der_deploy_setzt_den_neuen_tag_und_merkt_sich_den_vorherigen() {
    docker_attrappe
    deployen bbbbbbb >/dev/null || return 1

    gleich "$(env_wert WAECHTER_TAG)" bbbbbbb || return 1
    gleich "$(env_wert WAECHTER_TAG_VORHER)" aaaaaaa || return 1
    gleich "$(env_wert APP_DOMAIN)" waechter.test || return 1
    # compose bekommt den neuen Tag schon, bevor er in .env steht.
    grep -qx "docker compose pull \[WAECHTER_TAG=bbbbbbb\]" "$T/aufrufe" || fehler "kein pull mit dem neuen Tag" || return 1
    grep -q "^docker compose up -d .*--wait.*\[WAECHTER_TAG=bbbbbbb\]" "$T/aufrufe" || fehler "kein up -d --wait mit dem neuen Tag" || return 1
    # Weg kommen nur Images, die weder aktuell noch vorherig sind.
    gleich "$(grep '^docker image rm' "$T/aufrufe" | sed 's/ \[.*//')" \
        "docker image rm ghcr.io/anna/vertrags-waechter-backend:ccccccc ghcr.io/anna/vertrags-waechter-frontend:ccccccc"
}

test_der_rollback_ist_ein_deploy_mit_dem_vorherigen_tag() {
    docker_attrappe
    deployen bbbbbbb >/dev/null || return 1
    deployen "$(env_wert WAECHTER_TAG_VORHER)" >/dev/null || return 1

    gleich "$(env_wert WAECHTER_TAG)" aaaaaaa || return 1
    gleich "$(env_wert WAECHTER_TAG_VORHER)" bbbbbbb
}

test_ein_ungueltiger_tag_aendert_nichts() {
    docker_attrappe
    local vorher; vorher=$(cat "$T/server/.env")
    if deployen 'latest; rm -rf /' 2>/dev/null; then fehler "kein Fehler"; return 1; fi
    gleich "$(cat "$T/server/.env")" "$vorher" || return 1
    [ ! -e "$T/aufrufe" ] || fehler "docker aufgerufen"
}

test_startet_der_neue_stand_nicht_sauber_nennt_der_deploy_den_rollback() {
    docker_attrappe
    local ausgabe
    if ausgabe=$(DOCKER_EXIT=1 deployen bbbbbbb 2>&1); then fehler "kein Fehler"; return 1; fi
    [[ $ausgabe == *"./deploy.sh aaaaaaa"* ]] || fehler "Ausgabe: $ausgabe"
}

test_ein_gescheiterter_deploy_laesst_env_beim_letzten_sauberen_stand() {
    docker_attrappe
    local vorher; vorher=$(cat "$T/server/.env")
    DOCKER_EXIT=1 deployen bbbbbbb >/dev/null 2>&1 && { fehler "kein Fehler"; return 1; }
    gleich "$(cat "$T/server/.env")" "$vorher" || return 1

    # Der nächste Deploy merkt sich den Stand, der zuletzt sauber lief, nicht den gescheiterten.
    deployen ccccccc >/dev/null || return 1
    gleich "$(env_wert WAECHTER_TAG)" ccccccc || return 1
    gleich "$(env_wert WAECHTER_TAG_VORHER)" aaaaaaa
}

# --- Ablauf ------------------------------------------------------------------

for test in $(declare -F | awk '{print $3}' | grep '^test_'); do
    T=$(mktemp -d)
    if (cd "$T" && $test); then
        bestanden=$((bestanden + 1)); echo "ok   ${test#test_}"
    else
        fehlgeschlagen=$((fehlgeschlagen + 1)); echo "FEHL ${test#test_}"
    fi
    rm -rf "$T"
done
echo "$bestanden bestanden, $fehlgeschlagen fehlgeschlagen"
[ "$fehlgeschlagen" -eq 0 ]
