#!/usr/bin/env bash
# Legt synthetische Demo-Tickets und Work Items über die API an.
# Nur für lokale Demos mit dem Spring-Profil `golden-path` (Demo-Konten tom/paul/rita/admin).
# Nicht gegen Produktion ausführen.
set -euo pipefail

base_url="${SPECLAB_DEMO_URL:-http://localhost:8080}"
username="${SPECLAB_DEMO_USERNAME:-tom}"
password="${SPECLAB_DEMO_PASSWORD:-golden-path-demo}"
tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT
cookies="$tmp_dir/cookies.txt"

# Login mit CSRF-Token (XSRF-TOKEN-Cookie wird als Header zurückgesendet).
curl -sS -o /dev/null -c "$cookies" -b "$cookies" "$base_url/api/auth/me"
xsrf="$(awk '$6 == "XSRF-TOKEN" {print $7}' "$cookies")"
login_status="$(curl -sS -o /dev/null -w '%{http_code}' -c "$cookies" -b "$cookies" \
  -H "X-XSRF-TOKEN: $xsrf" -H 'Content-Type: application/json' \
  -X POST "$base_url/api/auth/login" \
  --data-binary "{\"username\":\"$username\",\"password\":\"$password\"}")"
if [[ "$login_status" != "200" ]]; then
  echo "Login als $username fehlgeschlagen (HTTP $login_status). Läuft das Backend mit SPRING_PROFILES_ACTIVE=golden-path?" >&2
  exit 1
fi

post() {
  local path="$1" body="$2" body_file="$tmp_dir/body.json" status
  printf '%s' "$body" > "$body_file"
  xsrf="$(awk '$6 == "XSRF-TOKEN" {print $7}' "$cookies")"
  status="$(curl -sS -o "$tmp_dir/resp.json" -w '%{http_code}' -c "$cookies" -b "$cookies" \
    -H "X-XSRF-TOKEN: $xsrf" -H 'Content-Type: application/json' \
    -X POST "$base_url$path" --data-binary "@$body_file")"
  if [[ "$status" != "201" ]]; then
    echo "POST $path fehlgeschlagen (HTTP $status)" >&2
    cat "$tmp_dir/resp.json" >&2
    return 1
  fi
  grep -o '"key":"[^"]*"' "$tmp_dir/resp.json" | head -n 1
}

# Tickets (ASCII-only, damit Shell-Kodierung unter Windows keine Umlaute zerlegt).
post /api/tickets '{"title":"Zahlungs-Retry bei Timeouts","type":"Story","priority":"HIGH","description":"Fehlgeschlagene Zahlungen automatisch erneut versuchen, damit weniger Bestellungen verloren gehen."}'
post /api/tickets '{"title":"Mehrsprachige Vertragsdokumente","type":"Story","priority":"MEDIUM","description":"Vertragsdokumente auf Deutsch, Englisch und Franzoesisch erzeugen."}'
post /api/tickets '{"title":"Dashboard fuer Schadensmeldungen","type":"Epic","priority":"HIGH","description":"Offene Schadensmeldungen mit Status und Frist anzeigen."}'
post /api/tickets '{"title":"Rate-Limit fuer die oeffentliche API","type":"Task","priority":"MEDIUM","description":"Begrenzung je Client, um Missbrauch zu verhindern."}'
post /api/tickets '{"title":"Login-Fehler nach Session-Timeout","type":"Bug","priority":"LOW","description":"Nach Ablauf der Sitzung wird die Anmeldemaske nicht angezeigt."}'

# Work Items aus Tickets erzeugen (Ticket-Keys entstehen fortlaufend; Reihenfolge wie oben).
for key in $(curl -sS -b "$cookies" "$base_url/api/tickets/open" | grep -o '"key":"PROJ-[0-9]*"' | sed 's/"key":"//;s/"//' | sort -t- -k2 -n | head -n 2); do
  post /api/work-items/from-ticket "{\"ticketKey\":\"$key\"}"
done

echo "Demo-Daten angelegt. Anmeldung: tom / paul / rita / admin (Passwort: golden-path-demo, sofern nicht überschrieben)."
