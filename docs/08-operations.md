# Betrieb (Operations)

Dieses Dokument beschreibt den Betrieb von SpecLab mit Docker Compose: die Betriebsarten, die nötigen
Umgebungsvariablen, Daten und Backups, Health-Probes, SSO (OIDC), API-Tokens, Multi-Projekt-Betrieb und den Betrieb hinter einem HTTPS-Proxy.

## Betriebsarten

| Betriebsart | Start | Datenbestand | KI |
|---|---|---|---|
| **Standalone** | `SPECLAB_SPRING_PROFILES=standalone docker compose up -d --build` | eigenes PostgreSQL; keine Schwester-Dienste | Anthropic Claude (`ANTHROPIC_API_KEY` erforderlich) |
| **Integrated** | `SPECLAB_SPRING_PROFILES=integrated docker compose up -d --build` | eigenes PostgreSQL | company-mcp Gateway (Base-URL, Token und Tenant-ID erforderlich) |
| **Produktion** | `SPECLAB_SPRING_PROFILES=prod docker compose up -d --build` | nur Schema, keine Seed-Daten | Anthropic Claude; alternativ `integrated,prod` für company-mcp |

Eine Datenbank, die mit einer älteren Version mit Seed-Daten angelegt wurde, enthält
Flyway-Versionen (`2`, `5`), die es nicht mehr gibt. Der Start bricht dann mit `Detected applied migration not resolved locally`
ab. Abhilfe: `docker compose down -v` (Daten gehen verloren).

## Umgebungsvariablen

| Variable | Pflicht | Wirkung |
|---|---|---|
| `ANTHROPIC_API_KEY` | bei `standalone` und `prod` ohne `integrated` ja | Fehlt oder ist leer (oder `missing`), bricht der Backend-Start mit einer Fehlermeldung ab. |
| `SPECLAB_SPRING_PROFILES` | nein (Standard `standalone`) | `standalone`, `integrated`, `prod` oder `integrated,prod`; `golden-path` bleibt eine separate Demo. |
| `SPECLAB_AI_GATEWAY_BASE_URL` | bei `integrated` ja | company-mcp Gateway-Basis, typischerweise `http://host.docker.internal:8080/llm/v1`. |
| `SPECLAB_AI_GATEWAY_TOKEN` | bei `integrated` ja | Service-Token für das company-mcp Gateway. |
| `SPECLAB_AI_GATEWAY_TENANT_ID` | bei `integrated` ja | UUID des Gateway-Mandanten. |
| `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` | beim ersten Start empfohlen | Legt ein Admin-Konto an, solange kein Konto existiert. |
| `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` | Pflicht, wenn Benutzername gesetzt ist | Mindestens 10 Zeichen. |
| `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` | Pflicht, wenn Benutzername gesetzt ist | Persona-ID. Fehlt die Persona, wird sie als Rolle `RE` angelegt. |
| `SPECLAB_AUTH_LOCAL_LOGIN_ENABLED` | nein (Standard `true`) | Steuert die lokale Passwort-Anmeldung. Wenn `false`, ist regulären Nutzern nur SSO gestattet; Notfall-Admins können sich weiterhin lokal anmelden. |
| `SPECLAB_AUTH_LINK_SSO_BY_USERNAME` | nein (Standard `false`) | `true` übernimmt beim ersten SSO-Login ein lokales Konto oder eine Persona mit gleichem Namen. Nur für die Umstellung einschalten, siehe [Just-in-Time Provisioning](#just-in-time-jit-provisioning--gruppen-mapping). |
| `SPECLAB_WORKFLOW_AUTO_APPROVE` | nein (Standard `false`) | `true` führt Stufenwechsel automatisch aus (Entwurf → Vorschlag nach `SpecSubmitted`, Freigabe-Folgeschritte). Für lokale Demos auf `true` setzen; in Produktion bewusst entscheiden. |
| `SPECLAB_DB_USER` | ja | Datenbank-Benutzer; fehlt er, bricht `docker compose` mit einer Meldung ab, die die Variable nennt. |
| `SPECLAB_DB_PASSWORD` | ja | Datenbank-Passwort; Pflicht wie oben. Auch ohne Compose gibt es keinen Default: Ohne Passwort startet das Backend nicht. |
| `SPECLAB_DB_NAME` | nein (Standard `speclab`) | Name der Datenbank. |

Beispiel für den ersten Produktionsstart:

```bash
cp .env.example .env    # Werte prüfen und anpassen — die .env ist git-ignoriert
SPECLAB_SPRING_PROFILES=prod \
ANTHROPIC_API_KEY=sk-ant-... \
SPECLAB_DB_USER=speclab-owner \
SPECLAB_DB_PASSWORD='sicheres-passwort' \
SPECLAB_BOOTSTRAP_ADMIN_USERNAME=admin \
SPECLAB_BOOTSTRAP_ADMIN_PASSWORD='mindestens-zehn-zeichen' \
SPECLAB_BOOTSTRAP_ADMIN_PERSONA=admin \
docker compose up -d --build
```

Die Datenbank-Zugangsdaten kommen aus der Umgebung (`.env` oder Export); das `docker-compose.yml` enthält keine
festen Werte mehr. Bestehende Volumes behalten ihren einmal gesetzten Benutzer und das einmal gesetzte Passwort
(`POSTGRES_*` wirkt nur bei der ersten Initialisierung) — nachträglich ändern: SQL `ALTER ROLE`/`ALTER DATABASE`
und `.env` anpassen.

Der Host-Port der Datenbank (`5432`) ist nur an `127.0.0.1` gebunden.

## Single Sign-On (OIDC / OAuth2)

SpecLab unterstützt Unternehmens-Login via OpenID Connect (z. B. Azure AD / Entra ID, Okta, Keycloak).

### OIDC Konfiguration

Um einen OIDC-Provider zu aktivieren, werden die Standard-Spring-Security-Umgebungsvariablen konfiguriert:

| Variable | Beispiel | Beschreibung |
|---|---|---|
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_CLIENT_ID` | `speclab-client-id` | Client ID der OAuth2/OIDC App-Registrierung |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_CLIENT_SECRET` | `secret...` | Client Secret |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_SCOPE` | `openid,profile,email` | Angeforderte OIDC Scopes |
| `SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_COMPANY_ISSUER_URI` | `https://login.microsoftonline.com/{tenant-id}/v2.0` | OIDC Issuer URI für Discovery (`.well-known/openid-configuration`) |

> [!NOTE]
> `docker-compose.yml` und `compose.prod.yml` reichen weder diese Variablen noch `SPECLAB_AUTH_LOCAL_LOGIN_ENABLED` und `SPECLAB_AUTH_LINK_SSO_BY_USERNAME` an das Backend weiter. Ein Eintrag in `.env` allein wirkt deshalb nicht. Ergänze sie in einer eigenen Override-Datei unter `services.backend.environment`.

### Just-in-Time (JIT) Provisioning & Gruppen-Mapping

Beim ersten SSO-Login wird automatisch ein `AppUser` und eine verknüpfte `Persona` angelegt.
Übermittelte IdP-Gruppen (`groups`-Claim im Token) werden automatisch mit den für Projekte konfigurierten `ProjectGroupMapping`-Regeln synchronisiert. Mitglieder erhalten dadurch automatisch Rollen in Projekten, ohne manuelles Hinzufügen.

Ein SSO-Konto hängt an Aussteller und Kennung des IdP (`iss` und `sub`), nicht am Benutzernamen. Gesperrte Konten werden abgewiesen. Gehört der Benutzername schon zu einem lokalen Konto, einer vorhandenen Persona oder einer anderen SSO-Identität, lehnt SpecLab die Anmeldung ab. Der Grund steht im Audit-Log (`AUTH_LOGIN_FAILURE`). SSO-Konten aus älteren Versionen werden bei der nächsten Anmeldung verknüpft.

Sollen bestehende lokale Konten beim ersten SSO-Login übernommen werden, setze für die Umstellung `SPECLAB_AUTH_LINK_SSO_BY_USERNAME=true`. Schalte das nur ein, wenn Benutzernamen beim IdP nicht frei wählbar sind, und danach wieder aus.

### Lokale Anmeldung deaktivieren

Für reine SSO-Umgebungen kann die lokale Passwort-Anmeldung für reguläre Nutzer deaktiviert werden:

```bash
SPECLAB_AUTH_LOCAL_LOGIN_ENABLED=false
```

Notfall-Administratoren (`admin = true`) können sich bei Bedarf weiterhin lokal anmelden.

---

## API-Tokens

SpecLab unterstützt persönliche und Service-API-Tokens für CI/CD-Pipelines und Agenten (`slk_...`).

### Verwendung

Im HTTP-Request wird der Token als Bearer-Token im `Authorization`-Header übergeben:

```http
GET /api/work-items HTTP/1.1
Host: localhost:8080
Authorization: Bearer slk_live_xxxxxxxxxxxxxxxxxxxxxxxx
```

Ein Token gilt nur, solange das Konto der Person aktiv ist, die es erstellt hat.

Ein Token erreicht nur das Projekt, an das es gebunden ist, und nur, solange die Person dort Mitglied ist. Ein Token ohne Projekt erreicht keine Projektdaten, auch nicht die Gate-3-Abfrage. Projekt, Mitglieder, Wissen und Retros lesen braucht `project:read`, der Ablauf eines Features `workflow:read`, Änderungen am Ablauf `workflow:trigger`. Tokens, Projekte, Mitglieder, Wissen, Tickets und Workflow-Vorlagen ändert nur eine angemeldete Person.

### Sicherheitsinvariante: Freigabe-Verbot

> [!CAUTION]
> **API-Tokens dürfen unter keinen Umständen Freigaben in Gateways erteilen.**
> Der Endpunkt `/api/workflow/approve` verlangt zwingend eine aktive menschliche Benutzersitzung. Aufrufe mit API-Tokens werden serverseitig mit HTTP `403 Forbidden` / `DomainRuleViolation` abgewiesen.

### Spec-Export und MCP (lesend)

Freigegebene Spec-Versionen (Status `APPROVED`, `SUPERSEDED`) sind für Entwickler-Werkzeuge lesbar:

- **Markdown-Paket:** `GET /api/export/specs/{versionId}` mit Token, liefert eine Datei mit Versions-ID, Anforderungen, Quellen, Szenarien, Annahmen, Entscheidungen, Glossar und Standards.
- **Factory-Spec-Paket:** `GET /api/export/specs/{versionId}/factory-spec` mit API-Token (Scope `spec:export`, Rolle DEV oder QA) oder `GET /api/specs/{versionId}/factory-spec` mit menschlicher Sitzung. Die Sitzung nutzt dieselbe Projekt-Leseberechtigung wie der ZIP-Export; API-Tokens werden am Sitzungs-Endpunkt mit `403` abgewiesen. Beide Endpunkte liefern Markdown mit YAML-Frontmatter im gemeinsamen Format `factory-spec/v1` (`text/markdown`) und den SHA-256-Hash im Header `X-Factory-Spec-Hash`. Vor der Ausgabe prüft `StructuralFactorySpecValidator` Pflichtabschnitte, Frontmatter, Akzeptanzkriterien und Feldlängen. Die Regeln sind lokal nach vorhandenen Validator-Implementierungen umgesetzt; es gibt noch keine gemeinsam genutzte Validator-Abhängigkeit. Das Paket wird zum Download bereitgestellt und nicht automatisch an externe Werkzeuge übertragen.
- **Freigaben für ReleaseProof:** `GET /api/export/specs/{versionId}/approvals` mit API-Token (Scope `spec:export`, gleiche Regeln wie beim Paket) liefert die Gate-1-Freigaben als JSON mit `ref`, `version`, `by` und `at` für `releaseproof --approvals`. Die Seite „Für den Release-Nachweis“ kopiert dagegen die Review-Freigaben. Die beiden Quellen sind noch nicht vereinheitlicht; welche Freigabe der Nachweis zählt, muss vor dem Pilot festgelegt werden.
- **MCP-Server:** `POST /mcp` (JSON-RPC 2.0, Streamable HTTP mit einer JSON-Antwort je Anfrage). Werkzeuge `search_specs` und `get_spec`, Ressourcen `speclab://spec/{versionId}`. Liefert dasselbe Paket wie der Export.

Regeln:
- Das Token braucht den Scope `spec:export` und ein **Projekt**. Ein Token mit `spec:export` ohne Projekt wird beim Anlegen abgelehnt.
- Der Ersteller des Tokens muss die Rolle **DEV** oder **QA** haben. Die Rolle wird bei jedem Zugriff geprüft; verliert die Person sie, verliert das Token den Zugriff.
- Ein strukturell ungültiges Factory-Spec-Paket wird mit `422` und einer Liste aus Pfad und Fehlermeldung abgelehnt. Bei nicht verfügbarem Validator wird `503` geliefert; ein Paket wird in beiden Fällen nicht ausgegeben.
- Der Ticket-Plan steht als lesbarer Snapshot im Abschnitt `## Hintergrund`; ob er strukturiert übernommen wird, hängt vom Importmodell des Zielsystems ab.
- Fremde Projekte und Entwürfe, Versionen in Prüfung oder archivierte Versionen erscheinen als „nicht gefunden“.
- Der MCP-Server ist ausschließlich lesend. Er schreibt nichts ins Repository und nicht nach Jira.

### Ticket-Ableitung (nur lokal)

Die Ticket-Vorschau (`GET /api/specs/{versionId}/ticket-plan`) zeigt je Anforderung Titel, Szenarien, „Blockiert durch“ und die Aktion. Erst `POST /api/specs/{versionId}/tickets` mit `{"confirm": true}` legt Tickets an.

- Tickets entstehen in der lokalen Ticket-Tabelle (`local_ticket`). SpecLab legt **keine** Issues in Jira an und setzt dort keine Verknüpfungen. „Blockiert durch“ steht in der Ticket-Beschreibung.
- Ein Wiederholungslauf nach einem Abbruch legt kein zweites Ticket an: jedes Ticket trägt den Marker `speclab:<requirementKey>` in der Beschreibung.
- Eine geänderte Anforderung aktualisiert ihr Ticket; eine entfernte Anforderung schließt es (Status `Done`), ohne es zu löschen.

### Rückfragen zur Spec

Eine Entwicklerin oder ein Entwickler (Rolle DEV) stellt eine Rückfrage zur **aktuellen, freigegebenen** Version (`POST /api/specs/{versionId}/questions`). PO und BA beantworten sie (`POST /api/spec-questions/{id}/answer`). Rückfragen ändern keine freigegebene Version; eine Änderung läuft über eine neue Version und Freigabe.

### Spec-Retro (Welle 6)

Eine Retro liest den Verlauf eines Arbeitspunkts und schlägt Wissenseinträge vor (`POST /api/work-items/{key}/retros`; `GET /api/work-items/{key}/retros` listet die bisherigen Läufe).

- Starten dürfen PO, BA, RE, DEV und QA. Die Rolle VIEWER darf keine Retro starten.
- Voraussetzung ist mindestens eine Spec-Version mit Status `APPROVED`. `SUPERSEDED` und `ARCHIVED` zählen nicht; sonst antwortet der Server mit 409 und einer verständlichen Meldung.
- Externe Notizen sind reiner Text: bis zu 5 Notizen, je höchstens 4.000 Zeichen, die Quelle höchstens 500 Zeichen.
- Jede Feststellung verweist auf den Verlauf (Spec-Versionen, Rückfragen, Reviews usw.). Der Server prüft diese Verweise; Feststellungen ohne gültigen Beleg werden verworfen.
- Vorschläge haben den Status `PROPOSED`, bis eine Kuratorin oder ein Kurator sie annimmt. Erst angenommene Einträge gelangen in Prompts.
- Ein abgelehnter oder entfernter Vorschlag wird an der Retro als „abgelehnt oder entfernt“ angezeigt.
- Jeder Lauf schreibt die Audit-Aktion `RETRO_COMPLETED`.

---

### Einreichung mit offenen Befunden

Eine Spec mit gelber oder roter Qualitätsampel lässt sich nur mit `confirmWarnings: true` und einer Begründung in `overrideReason` (mind. 10 Zeichen) einreichen. Die Begründung und die Befundcodes stehen im Audit-Log als `SPEC_SUBMITTED_WITH_FINDINGS` (Zielart `SPEC_VERSION`). Die Kette lässt sich wie bei allen Audit-Einträgen mit `POST /api/audit/verify` prüfen.

## Multi-Projekt-Betrieb & Rollen

SpecLab trennt Arbeitspakete, Workflows und Freigaben projektbezogen:

- **Projekt-Isolation & Anti-Enumeration:** Benutzer ohne Zugriff auf ein Projekt erhalten bei Abfrage `404 Not Found` (keine Enumeration existierender Projektnamen).
- **Gate überspringen:** Ein Stufenwechsel mit `force: true` ist Projekt- und Org-Admins vorbehalten. API-Tokens dürfen es nie.
- **Projekt-Rollen (RBAC):** `PROJECT_ADMIN`, `RE`, `DEV`, `QA`, `PO`, `VIEWER`.
- **Projektbezogene Freigaben:** Gate-Prüfungen (z. B. Product-Owner-Freigabe für Spezifikationen) prüfen die Rolle des Benutzers **in dem jeweiligen Projekt**. Ein Nutzer mit PO-Rolle in Projekt A kann keine Gateways in Projekt B genehmigen, wenn er dort nur VIEWER oder kein Mitglied ist.

---

## Daten und Backup

- Die Daten liegen im Volume `speclab_postgres_data` (Projektname `speclab`, Volume `postgres_data`).
- `docker compose down` behält das Volume. `docker compose down -v` löscht es.
- Backup:

  ```bash
  docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' > speclab-backup.sql
  ```

- Restore in eine leere Datenbank (vorher `docker compose down -v` und `docker compose up -d db`):

  ```bash
  docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < speclab-backup.sql
  ```

## Health und Probes

| Endpunkt | Zugriff | Zweck |
|---|---|---|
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
- Nginx setzt eine Content-Security-Policy (`script-src 'self'`, `style-src 'self' 'unsafe-inline'`, `connect-src 'self'`, `frame-ancestors 'self'`). Scripts kommen nur aus dem eigenen Build. Neue Drittquellen (Fonts, CDN, Analytics) müssen hier freigegeben werden.
- Nginx setzt `X-Forwarded-For` auf die Client-IP. Die Login-Sperre (siehe unten) braucht diesen Header, sonst teilen sich alle Nutzer die Adresse des Frontend-Containers. Der Backend-Port ist in Compose nicht veröffentlicht, daher kann der Header nur über Nginx ankommen. Bei einem vorgeschalteten Load Balancer muss dieser ebenfalls `X-Forwarded-For` setzen.

## Login-Sperre

- Nach 5 fehlgeschlagenen Anmeldungen innerhalb von 15 Minuten ist die Kombination aus Client-IP und Benutzername 15 Minuten gesperrt. Die Antwort ist `429` mit Header `Retry-After` (Sekunden). Auch das richtige Passwort wird in dieser Zeit nicht geprüft.
- Eine erfolgreiche Anmeldung setzt den Zähler zurück. Andere Benutzernamen und andere IP-Adressen sind nicht betroffen.
- Ereignisse landen im Audit-Log als `AUTH_LOGIN_FAILURE` mit Grund `THROTTLED`.
- Sperrzähler liegen in `login_throttle_state` in PostgreSQL. Sie bleiben bei Neustarts erhalten und werden von allen Backend-Instanzen gemeinsam verwendet. Persistiert wird nur ein SHA-256-Digest der Kombination aus Client-IP und normalisiertem Benutzernamen; der Klartextschlüssel wird nicht gespeichert. Ein stündlicher Job entfernt Einträge, die älter als 24 Stunden und nicht mehr aktiv sind.
- Der Container spricht nur HTTP. Für den Betrieb im Internet HTTPS vor dem Container terminieren, zum Beispiel mit
  Caddy, Traefik oder einem Load Balancer (Cloudflare, AWS ALB). Dort gehört auch HSTS hin.

## Typische Fehler

| Meldung | Ursache | Abhilfe |
|---|---|---|
| `Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY` | Kein oder ungültiger Key | `ANTHROPIC_API_KEY` setzen |
| `Detected applied migration not resolved locally` | Datenbank stammt aus einer Version mit Seed-Daten (Flyway-Versionen `2`, `5`) | `docker compose down -v`, dann neu starten (Daten gehen verloren) |
| Backend bleibt `unhealthy`, Frontend startet nicht | Backend-Start fehlgeschlagen | `docker compose logs backend` lesen |

## Prüfung der Deployment-Dateien

Dieselben Prüfungen laufen in der CI (Job `docker` in `.github/workflows/ci.yml`):

```bash
docker compose config -q
docker build -t speclab-backend:ci backend
docker build -t speclab-frontend:ci frontend
```

## Repository-Anbindung

SpecLab liest nur aus dem Code-Repository (Branches, Codesuche). Es öffnet und merged keine Merge-Requests und schreibt nicht ins Repository.
Das Dienstkonto der Repository-Anbindung braucht daher nur Leserechte.

## Jira-Anbindung

Standard ist die lokale Ticket-Anbindung (`LocalTicketAdapter`, Tabelle `local_ticket`, zunächst leer). Mit `SPECLAB_JIRA_ENABLED=true` schaltet SpecLab auf
Jira Cloud um. Die lokalen Tickets sind dann nicht mehr sichtbar.

| Variable | Pflicht bei Jira | Wirkung |
|---|---|---|
| `SPECLAB_JIRA_ENABLED` | ja | `true` aktiviert die Jira-Anbindung |
| `SPECLAB_WEBHOOKS_ALLOW_HTTP` | nein (Standard `false`) | Erlaubt `http://`-Ziele für Webhooks. Nur für lokale Tests. |
| `SPECLAB_WEBHOOKS_ALLOW_PRIVATE_TARGETS` | nein (Standard `false`) | Erlaubt interne Ziel-Adressen für Webhooks. Nur für lokale Tests. |
| `SPECLAB_WEBHOOKS_TIMEOUT` / `SPECLAB_WEBHOOKS_POLL_INTERVAL` | nein (Standard `PT5S`) | Zeitlimit je Versand und Abfrageintervall des Relays. |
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

## Audit, Compliance-Export und Retention (Stufe 4, Welle 1)

Die Seite `/audit` bietet die Ereignisliste, Projekt-/Aktions-/Zeitfilter, CSV-Export und die Prüfung der SHA-256-Kette. Die Datumsfilter beziehen sich auf UTC; Ereigniszeiten werden im Browser lokal angezeigt. Admins und Auditoren dürfen diese Funktionen nutzen. Der Reiter „Compliance & Trace“ am Work Item zeigt Workshop-Fragen und Antworten, Entscheidungen, Spec-Versionen, Review-Freigaben, historische Workflow-Gate-Rollen, Stufenwechsel und Release-Nachweise. JSON enthält den Audit-Kopf-Hash und den Erzeugungszeitpunkt; Markdown lässt sich direkt herunterladen.

| Endpunkt | Zweck |
|---|---|
| `GET /api/audit` | Seitenweise Ereignisse; `projectId`, `action`, `from`, `to`, `page`, `size` (1–100) |
| `POST /api/audit/verify` | Kette prüfen; bei Manipulation `firstCorruptedSeq` |
| `GET /api/audit/export/csv` | CSV mit denselben Filtern wie die Ereignisliste |
| `GET /api/compliance/trace/{key}` | Trace als JSON |
| `GET /api/compliance/trace/{key}/export` | Trace als Markdown-Anhang |

Alle Endpunkte erfordern `ADMIN` oder `AUDITOR`. Schreibende Session-Anfragen, auch die Kettenprüfung, erfordern den üblichen CSRF-Header. API-Tokens erhalten keinen Audit-Zugriff. Autorisierte Zugriffs- und Exportanfragen werden vor der Verarbeitung als `AUDIT_ACCESS_REQUESTED` aufgezeichnet; das Ereignis bestätigt die Anfrage, nicht den erfolgreichen Download.

Eine separate Auditorrolle wird durch einen Admin mit `PATCH /api/admin/users/{id}/auditor` und `{"auditor":true}` vergeben bzw. mit `false` entfernt. Ein Admin-Konto kann nicht zugleich Auditor sein. Der Rollenwechsel beendet die Sessions; bei Vergabe der Auditorrolle werden bestehende Tokens widerrufen. Nach erneuter Anmeldung sind Audit/Trace lesbar und Kettenprüfungen möglich, gewöhnliche Schreibzugriffe und Freigaben bleiben gesperrt. Auditoren sehen alle aktiven Projekte im Projektfilter.

### Retention konfigurieren

| Eigenschaft / Umgebungsvariable | Standard | Bedeutung |
|---|---|---|
| `speclab.retention.prompt-days` / `SPECLAB_RETENTION_PROMPT_DAYS` | `90` | Prompt- und Antworttexte älter als diese Anzahl Tage bereinigen |
| `speclab.retention.pseudonymization-enabled` / `SPECLAB_RETENTION_PSEUDONYMIZATION_ENABLED` | `true` | Pseudonymisierung deaktivierter Konten ausführen |
| `speclab.retention.pseudonymization-days` / `SPECLAB_RETENTION_PSEUDONYMIZATION_DAYS` | `90` | Wartezeit ab Deaktivierung |
| `speclab.retention.cron` / `SPECLAB_RETENTION_CRON` | `0 0 3 * * *` | Nächtlicher Lauf; `-` deaktiviert die automatische Ausführung |
| `speclab.retention.zone` / `SPECLAB_RETENTION_ZONE` | `UTC` | Zeitzone des Zeitplans |

Tagesfristen müssen mindestens 1 sein; ungültige Konfiguration verhindert den Start. Der LLM-Gateway speichert System-/Nutzereingaben als JSON-Array in `llm_call.prompt_text` und die Antwort in `response_text`. Die Retention ersetzt vorhandene alte Inhalte durch `[PURGED BY RETENTION POLICY]`. Modell, Provider, Tokenzahlen, Laufzeit, Zweck, Status und Zeitstempel bleiben erhalten. Bereits bereinigte Einträge werden nicht erneut gezählt. Historische Aufrufe ohne gespeicherte Texte werden übersprungen.

Deaktivierte Konten erhalten `disabled_at`; eine Reaktivierung setzt den Zeitpunkt zurück. Bei bereits deaktivierten Konten beginnt die Wartefrist mit Migration V12. Nach Fristablauf heißt die zugehörige Persona `Ehemalige Person #<12-stelliger Hash>`. Die Persona-ID und Referenzen in Freigaben bleiben bestehen; Namen werden beim Lesen über die Persona aufgelöst. Dies ist eine Pseudonymisierung des Anzeigenamens, keine vollständige Löschung von Kontodaten, Kommentaren oder Freitexten.

Jeder Bereinigungslauf erzeugt `RETENTION_PRUNED_LLM_CALLS` bzw. `RETENTION_PSEUDONYMIZED_PERSONAS` mit Anzahl und Frist, auch bei Anzahl 0. Datenänderung und zugehöriger Audit-Eintrag laufen in derselben Transaktion. Retention ist ein eigenes Modul, damit keine zyklische Abhängigkeit zwischen Audit und Identity entsteht. Sie ändert oder löscht keine Audit-Einträge. Bei mehreren Instanzen können mehrere Laufnachweise entstehen; die Datenoperationen sind idempotent.

### Prüfumfang und Betriebsgrenzen

Die Kette wird durch eine transaktionsweite PostgreSQL-Advisory-Sperre gegen parallele Schreibzugriffe geschützt, auch über mehrere Anwendungsinstanzen. Die Anwendung stellt keine Audit-Änderungs-/Löschendpunkte bereit; JPA behandelt Einträge als unveränderlich. Für produktiven Betrieb sollten Migrationen und Anwendung getrennte Datenbankrollen verwenden und `UPDATE`/`DELETE` auf `audit_log` für die Laufzeitrolle entzogen werden. Die enthaltenen Integrationstests manipulieren die Testdatenbank absichtlich direkt und prüfen die gemeldete Sequenznummer.

Die Prüfung erkennt Änderungen an verketteten Ereignissen und Lücken innerhalb der vorhandenen Kette. Ein extern verankerter Kopf-Hash, Schutz gegen vollständiges Neuschreiben bzw. Abschneiden des Kettenendes, PDF-Berichte, SIEM-Anbindung und ein kompletter personenbezogener Auskunftsexport gehören zum weiterführenden Compliance-Ausbau. Neue KI-generierte Spec-Entwürfe speichern die verantwortliche Persona-ID. Trace-Berichte lösen den aktuellen Anzeigenamen auf, zeigen Inhaltsdiffs zwischen Versionen und berechnen pro Inhalt einen SHA-256-Hash. Bei historischen oder automatisch kopierten Versionen ohne erfassten Autor wird `GAP_SPEC_AUTHOR_UNKNOWN` ausgegeben; Autoren werden nicht rückwirkend geraten. Die Inhaltsdiffs vergleichen die zum Berichtszeitpunkt gespeicherten Versionen, keine einzelnen Bearbeitungsschritte innerhalb eines Entwurfs. Frühere Gate-Ereignisse ohne historische Rollen werden als Nachweislücke angezeigt; fehlende Workshop-, Spec-, Freigabe- und Release-Nachweise werden nicht als vorhanden ausgegeben.
## CI-Smoke und Maven-Abhängigkeitsprüfung

Der CI-Job `docker` startet pro Lauf ein Compose-Projekt mit eindeutigem Namen, wartet auf PostgreSQL und die Health-Checks und prüft anschließend den öffentlichen Frontend-Proxy. `scripts/compose-smoke.sh` testet Bootstrap-Anmeldung, Zugriffsschutz ohne Anmeldung, CSRF-Schutz sowie das Anlegen und erneute Lesen eines Projekts. Der Job entfernt ausschließlich Stack und Volume dieses isolierten Projekts.

Für einen lokalen Smoke-Lauf die Datenbank- und Bootstrap-Admin-Variablen aus `.env.example` setzen, `docker compose up -d --build --wait` ausführen und danach `bash scripts/compose-smoke.sh` starten. `SPECLAB_SMOKE_URL` überschreibt die Frontend-Adresse. `docker compose down --volumes` nur für ein isoliertes Projekt verwenden; niemals für eine Datenbank mit aufzubewahrenden Daten.

Ein separater CI-Job löst Maven-Abhängigkeiten auf und scannt `backend/pom.xml` mit Trivy gegen die GitHub Advisory Database für Maven. High- und Critical-Befunde schlagen fehl; der JSON-Bericht wird als Workflow-Artefakt hochgeladen. Ein NVD-API-Key ist nicht erforderlich.

Voraussetzungen für `scripts/compose-smoke.sh`: Bash, `curl` und `jq` (auf GitHub-hosted Ubuntu vorinstalliert).

Der lokale Smoke erzeugt bei jedem Aufruf ein eindeutig benanntes Projekt, weil die API keine Projektlöschung anbietet. Nutze für wiederholte lokale Läufe daher am besten eine Testdatenbank; CI entsorgt die gesamte frische Datenbank nach dem Lauf.
