# Betrieb (Operations)

Dieses Dokument beschreibt den Betrieb von SpecLab mit Docker Compose: die beiden Betriebsarten, die nötigen
Umgebungsvariablen, Daten und Backups, Health-Probes und den Betrieb hinter einem HTTPS-Proxy.

## Betriebsarten

| Betriebsart | Start | Datenbestand | KI |
|---|---|---|---|
| **Produktion** (Standard) | `docker compose up -d --build` | nur Schema, keine Demo-Daten | Anthropic Claude (`ANTHROPIC_API_KEY` Pflicht) |
| **Demo** | `SPRING_PROFILES_ACTIVE=demo docker compose up -d --build` | Demo-Personas, Demo-Konten, Demo-Arbeitspakete | Skript-Modus ohne API-Key |

**Ein Profilwechsel braucht eine frische Datenbank.** Wer eine Datenbank erst im einen Modus und dann im anderen
startet, bekommt beim Start `Detected resolved migration not applied to database: 2`. Dann mit
`docker compose down -v` das Volume löschen und neu starten (alle Daten gehen dabei verloren).

## Umgebungsvariablen

| Variable | Pflicht | Wirkung |
|---|---|---|
| `ANTHROPIC_API_KEY` | im Produktionsbetrieb ja | Fehlt oder ist leer (oder `missing`), bricht der Backend-Start mit einer Fehlermeldung ab. |
| `SPECLAB_AI_PROVIDER` | nein (Standard `anthropic`) | `scripted` ist nur im Profil `demo` erlaubt. Ein Start im Produktionsprofil mit `scripted` bricht ab. |
| `SPRING_PROFILES_ACTIVE` | nein | `demo` aktiviert Demo-Daten und Demo-Konten. Ohne Wert gilt die Produktion. |
| `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` | beim ersten Start empfohlen | Legt ein Admin-Konto an, solange kein Konto existiert. |
| `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` | Pflicht, wenn Benutzername gesetzt ist | Mindestens 10 Zeichen. |
| `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` | Pflicht, wenn Benutzername gesetzt ist | Persona-ID. Fehlt die Persona, wird sie als Rolle `RE` angelegt. |

Beispiel für den ersten Produktionsstart:

```bash
ANTHROPIC_API_KEY=sk-ant-... \
SPECLAB_BOOTSTRAP_ADMIN_USERNAME=admin \
SPECLAB_BOOTSTRAP_ADMIN_PASSWORD='mindestens-zehn-zeichen' \
SPECLAB_BOOTSTRAP_ADMIN_PERSONA=admin \
docker compose up -d --build
```

Die Datenbank-Zugangsdaten sind derzeit fest im `docker-compose.yml` hinterlegt (`speclab` / `speclab`). Für einen
echten Betrieb müssen sie geändert werden, bevor der Stack im Netz erreichbar ist.

Der Host-Port der Datenbank (`5432`) ist nur an `127.0.0.1` gebunden.

## Daten und Backup

- Die Daten liegen im Volume `speclab_postgres_data` (Projektname `speclab`, Volume `postgres_data`).
- `docker compose down` behält das Volume. `docker compose down -v` löscht es.
- Backup:

  ```bash
  docker compose exec -T db pg_dump -U speclab speclab > speclab-backup.sql
  ```

- Restore in eine leere Datenbank (vorher `docker compose down -v` und `docker compose up -d db`):

  ```bash
  docker compose exec -T db psql -U speclab speclab < speclab-backup.sql
  ```

## Health und Probes

| Endpunkt | Zugriff | Zweck |
|---|---|---|\
| `/actuator/health/liveness` | ohne Anmeldung, nur im Container-Netz | Lebt der Prozess? |
| `/actuator/health/readiness` | ohne Anmeldung, nur im Container-Netz | Ist das Backend bereit? Der Compose-Healthcheck nutzt diesen Endpunkt. |
| `/actuator/metrics`, `/actuator/info` | nur Admin (Sitzung) | Betriebsdaten |

Nginx liefert `/actuator/` mit `404` aus. Die Probes sind also von außen nicht erreichbar. Prüfung im Container:

```bash
docker compose exec backend wget -qO- http://localhost:8080/actuator/health/readiness
```

Der Status der Container:

```bash
docker compose ps
```

## Nginx und HTTPS

- Der Frontend-Container (Nginx) veröffentlicht Port `8081` des Hosts und leitet `/api/` an das Backend weiter.
- Nginx setzt `X-Frame-Options`, `X-Content-Type-Options` und `Referrer-Policy`. Gehashte Assets unter `/assets/` werden ein Jahr lang gecacht (`immutable`).
- SSE-Streams (`/api/events`) werden ungepuffert durchgereicht.
- Der Container spricht nur HTTP. Für den Betrieb im Internet HTTPS vor dem Container terminieren, zum Beispiel mit
  Caddy, Traefik oder einem Load Balancer (Cloudflare, AWS ALB). Dort gehört auch HSTS hin.

## Typische Fehler

| Meldung | Ursache | Abhilfe |
|---|---|---|
| `Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY` | Kein oder ungültiger Key im Produktionsprofil | `ANTHROPIC_API_KEY` setzen oder `SPRING_PROFILES_ACTIVE=demo` verwenden |
| `Der AI-Provider 'scripted' ist nur im Profil 'demo' erlaubt` | `SPECLAB_AI_PROVIDER=scripted` ohne Demo-Profil | Provider auf `anthropic` setzen oder Demo-Profil aktivieren |
| `Detected resolved migration not applied to database: 2` | Profil auf derselben Datenbank gewechselt | `docker compose down -v`, dann neu starten (Daten gehen verloren) |
| Backend bleibt `unhealthy`, Frontend startet nicht | Backend-Start fehlgeschlagen | `docker compose logs backend` lesen |

## Prüfung der Deployment-Dateien

Dieselben Prüfungen laufen in der CI (Job `docker` in `.github/workflows/ci.yml`):

```bash
docker compose config -q
docker build -t speclab-backend:ci backend
docker build -t speclab-frontend:ci frontend
```

## Jira-Anbindung

Standard ist die Demo-Anbindung (Demo-Tickets aus `demo_jira_ticket`). Mit `SPECLAB_JIRA_ENABLED=true` schaltet SpecLab auf
Jira Cloud um. Die Demo-Tickets sind dann nicht mehr sichtbar.

| Variable | Pflicht bei Jira | Wirkung |
|---|---|---|
| `SPECLAB_JIRA_ENABLED` | ja | `true` aktiviert die Jira-Anbindung |
| `SPECLAB_JIRA_BASE_URL` | ja | z. B. `https://<site>.atlassian.net` |
| `SPECLAB_JIRA_EMAIL` | ja | Konto, unter dem der Token läuft |
| `SPECLAB_JIRA_API_TOKEN` | ja | API-Token; nur über die Umgebung, nie im Repository |
| `SPECLAB_JIRA_PROJECT_KEY` | ja | Projektschlüssel, z. B. `PROJ` |
| `SPECLAB_JIRA_POLL_INTERVAL` | nein (Standard `60s`) | Abstand zwischen zwei Abfragen |

Fehlt eine Pflichtvariable, bricht der Start mit einer Meldung ab, die den Namen der Variable nennt.

**Verhalten:**
- SpecLab legt keine Tickets in Jira an. Es verknüpft nur bestehende Tickets mit einem Feature.
- Statuswechsel im Workflow werden als Jira-Übergang gesendet. Ist der Übergang nicht erlaubt oder fehlt er, bleibt der
  Wechsel aus und das Ticket wird im Audit-Trail als `JIRA_SYNC_FAILED` vermerkt.
- Abfrage: Jira wird im eingestellten Intervall nach Änderungen an verknüpften Tickets gefragt. Ein Status, der keiner
  Stufe eindeutig zugeordnet ist, wird als `JIRA_DIVERGENCE` festgehalten. Der Workflow springt dabei nicht.
- Ist Jira vorübergehend nicht erreichbar, greift ein exponentielles Backoff (bis max. 5 Minuten) für die Abfrage,
  und der Status wird über `GET /api/integrations/jira/status` bzw. die Header-Statusanzeige im Frontend signalisiert.

**Bekannte Lücken:**
- Der eingehende Webhook (`/api/workflows/jira/sync`) ist nur mit Session erreichbar. Eine HMAC-Signatur (`SPECLAB_JIRA_WEBHOOK_SECRET`) fehlt noch und ist für Phase E geplant.

**Prüfung im Sandbox-Projekt (mit frischem Token):**
1. Mit `SPECLAB_JIRA_ENABLED=true` starten, ein Sandbox-Ticket verknüpfen.
2. Den Stufenwechsel in SpecLab auslösen und im Sandbox-Ticket den neuen Status prüfen (innerhalb des Abfrageintervalls).
3. Den Status direkt in Jira ändern und in SpecLab prüfen (Stufe oder `JIRA_DIVERGENCE`).
4. Den Token ungültig machen und prüfen, dass ein Fehlerlog erscheint und der Cursor nicht weiterläuft.
