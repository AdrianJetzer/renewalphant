#!/usr/bin/env bash
# Deploy und Rollback auf dem Server: ./deploy.sh <tag>
# Setzt den Image-Tag in .env, merkt sich den bisherigen als WAECHTER_TAG_VORHER, holt die Images und startet neu.
# Ein Rollback ist derselbe Aufruf mit dem vorherigen Tag: ./deploy.sh "$(sed -n 's/^WAECHTER_TAG_VORHER=//p' .env)"
set -euo pipefail
cd "$(dirname "$0")"

tag=${1:-}
# Der Tag ist ein Commit-SHA; alles andere wäre ein Tippfehler oder landete ungeprüft in .env.
[[ $tag =~ ^[0-9a-f]{7,40}$ ]] || { echo "Aufruf: ./deploy.sh <commit-sha>, nicht: '$tag'" >&2; exit 2; }
[ -f .env ] || { echo "Es fehlt die .env (Vorlage: env.example)." >&2; exit 1; }

wert() { sed -n "s/^$1=//p" .env | tail -n 1; }
setzen() {
    local schluessel=$1 neu=$2 tmp
    tmp=$(mktemp .env.XXXXXX)
    { grep -v "^$schluessel=" .env || true; echo "$schluessel=$neu"; } >"$tmp"
    chmod --reference=.env "$tmp" 2>/dev/null || chmod 600 "$tmp"
    mv "$tmp" .env
}

# In .env steht immer der Stand, der zuletzt sauber lief. Der neue kommt erst hinein, wenn er läuft.
bisher=$(wert WAECHTER_TAG)
if [ "$bisher" != "$tag" ]; then vorher=$bisher; else vorher=$(wert WAECHTER_TAG_VORHER); fi
echo "Deploy von $tag (vorher: ${vorher:-keiner})"

rollback_hinweis() {
    echo "Der neue Stand läuft nicht sauber. Logs: docker compose logs --tail 100 backend" >&2
    if [ -n "$vorher" ]; then echo "Rollback: ./deploy.sh $vorher" >&2; fi
}
trap rollback_hinweis ERR

# Eine Variable aus der Umgebung geht in compose der .env vor.
export WAECHTER_TAG=$tag
docker compose pull
# --wait wartet, bis die Healthchecks grün sind, und scheitert sonst.
docker compose up -d --remove-orphans --wait --wait-timeout 180
trap - ERR

setzen WAECHTER_TAG "$tag"
if [ -n "$vorher" ]; then setzen WAECHTER_TAG_VORHER "$vorher"; fi

# Alte Images aufräumen; der aktuelle und der vorherige Stand bleiben für einen Rollback ohne Registry.
registry=$(wert WAECHTER_REGISTRY)
veraltet=()
while read -r image; do
    [ -n "$image" ] && veraltet+=("$image")
done < <(
    docker image ls --format '{{.Repository}}:{{.Tag}}' \
        | grep -E "^$registry/vertrags-waechter-(backend|frontend):" \
        | grep -v -e ":$tag\$" ${vorher:+-e ":$vorher\$"} || true
)
if [ "${#veraltet[@]}" -gt 0 ]; then
    docker image rm "${veraltet[@]}" >/dev/null || echo "Warnung: Alte Images liessen sich nicht alle entfernen." >&2
fi
echo "Läuft: $tag"
