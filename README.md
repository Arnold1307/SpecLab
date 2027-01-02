# SpecLab

Arbeitsplatz für KI-gestütztes Spec-Driven Development. Requirements Engineers, POs und BAs erarbeiten Spezifikationen gemeinsam mit Claude: SpecLab stellt Rückfragen, deckt Lücken und Widersprüche auf, bewertet die Qualität und führt die Spec durch Review und drei Gates (Freigabe, Abnahme, Release) bis zum Ticket-Plan.

**Stand 01.01.2027:** Spring Boot 4.2.1 / Java 25, Flyway V1–V39 (inkl. Triage, Zyklen, Teilaufgaben, Roadmap, eigene Board-Spaltennamen, SSO-Identität), transaktionale Event-Outbox (`spec_event_outbox`), idempotenter Lodestar-Empfänger (`lodestar_idea_inbox`), gehärtete Sicherheits-Defaults (`SPECLAB_SECURE_COOKIES=true` als Anwendungs-Default, im lokalen HTTP-`docker-compose.yml` auf `false`, in `compose.prod.yml` erzwungen `true`, Pflicht-`SPECLAB_DB_PASSWORD`, `SPECLAB_DEMO_SEED=false`, HSTS) sowie Produktions-Overlay mit Caddy-Auto-TLS (`compose.prod.yml`). Das Vertragspaket `de.sdlc:sdlc-contracts:2.2.0` liegt vendoriert im Repo.

## So sieht es aus

| | |
|---|---|
| ![Board mit den Phasen von Entwurf bis Dev-Staging](docs/screenshots/app/03-board.png) **Board:** Jede Anforderung mit ihrer Phase, vom Entwurf bis zur Produktion | ![Werkstatt mit Rückfragen der KI](docs/screenshots/app/06-work-item-werkstatt.png) **Werkstatt:** Die KI fragt nach, bis die Anforderung klar ist |
| ![Spec mit Qualitätsampel](docs/screenshots/app/07-work-item-spec.png) **Spec:** Die Qualitätsampel nennt je Prüfpunkt den Grund | ![Release-Ansicht mit Freigabe nach Production](docs/screenshots/app/10-work-item-release.png) **Release:** Gate 3 mit Freigabe nach Production |

Alle Bilder zeigen das lokale Demo-System mit erfundenen Tickets. [Alle Ansichten](docs/screenshots/app/README.md)

## Funktionen

- Features und Work Items, Workshops, Spec-Dokumente mit Versionen und Qualitätsampel
- Review, Gate 1 (Freigabe), Gate 2 (Abnahme), Gate 3 (Release) mit Workflow-Vorlagen (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`), Eskalation und Benachrichtigungen
- Ticket-Plan aus der Spec, Jira-Synchronisation in beide Richtungen (lokale Fallback-Adapter ohne Jira)
- Export `factory-spec/v1` schreibt `checksum: sha256:` über den Rumpf nach dem schließenden Frontmatter, UTF-8 und `\n`. Die Zeile selbst liegt im Frontmatter und geht nicht in den Hash ein. Ziel und Ticket-Plan ändern ihn, ein geänderter Titel nicht.
- Projekt-Wissensbasis mit Vorschlägen (annehmen/ablehnen), Spec-Retro schlägt Wissenseinträge vor
- Projekte mit Rollen (PO/BA/RE/DEV/QA/VIEWER), IdP-Gruppen-Mapping, API-Token-Scopes
- Optionale SSO-Anmeldung (OIDC): Konten hängen an Aussteller und Kennung des IdP; Übernahme lokaler Konten nur auf Wunsch, siehe [Betrieb](docs/08-operations.md#single-sign-on-oidc--oauth2)
- Idempotenter Eingang für Lodestar-Events: `idea.accepted` erzeugt projektgebundenes Work Item plus Spec-Entwurf; `idea.rejected` wird quittiert, ohne ein Work Item anzulegen
- Hash-verketteter Audit-Log mit Prüfung und Export, Aufbewahrungsjob, verschlüsselte Einstellungen
- Board, Zeitachse, „Mein Tag“

## Technik

Spring Boot 4.2.1 / Java 25, Spring Modulith, Spring AI (Anthropic), Spring Security mit Session-Login (Spring Session JDBC), PostgreSQL mit Flyway · React 19, TypeScript, Vite, Tailwind · Vitest, Playwright · Docker Compose mit Nginx (und optional Caddy Auto-TLS in `compose.prod.yml`) · GitHub Actions

## Start

Docker Desktop muss laufen.

```bash
cp .env.example .env                       # einmalig: DB-Zugangsdaten; Compose bricht ohne sie ab
docker compose up -d db
cd backend && SPRING_PROFILES_ACTIVE=standalone ANTHROPIC_API_KEY=sk-... ./mvnw spring-boot:run   # http://localhost:8080
cd frontend && npm install && npm run dev                        # http://localhost:5173
```

Das Profil `standalone` nutzt den direkt konfigurierten Anthropic-Provider; ein
gültiger `ANTHROPIC_API_KEY` ist für den Backend-Start erforderlich. Die
Container-Compose-Datei startet standardmäßig PostgreSQL, Backend und Frontend
mit diesem Profil. `integrated` verwendet stattdessen den company-mcp-Gateway
und benötigt `SPECLAB_AI_GATEWAY_BASE_URL`, `SPECLAB_AI_GATEWAY_TOKEN` und
`SPECLAB_AI_GATEWAY_TENANT_ID`. Das separate `golden-path`-Profil bleibt eine
synthetische Demo und wird nicht automatisch aktiviert.

### Alles in Containern

```bash
ANTHROPIC_API_KEY=sk-... docker compose up -d --build   # http://localhost:8081
```

Betriebsarten, Umgebungsvariablen, Backups und Health-Probes: [`docs/08-operations.md`](docs/08-operations.md). Produktions-Deployment mit automatischem HTTPS (Caddy): [`docs/production-deploy.md`](docs/production-deploy.md).

## Anmeldung

Jede `/api/**`-Route außer den Auth-Endpunkten verlangt eine Sitzung (Cookie), sonst `401`.

- Ein erstes Admin-Konto entsteht beim Start über Umgebungsvariablen:
  - `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` – Benutzername (ohne diese Variable wird kein Konto angelegt)
  - `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` – Passwort, mindestens 10 Zeichen
  - `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` – Persona-ID; fehlt die Persona, wird sie mit Rolle `RE` angelegt
- Weitere Konten legt ein Admin über `/api/admin/users` an ([`docs/06-api-reference.md`](docs/06-api-reference.md)).
- Für Token der projektgebundenen Scopes `idea:import` und `spec:export` muss bei der Erstellung ein Projekt ausgewählt werden.
- Für `idea:import` muss die erstellende Persona außerdem im gewählten Projekt die Rolle `PO` haben. Das Token nur im Secret-Store des Lodestar-Runtimes hinterlegen; nicht in Git oder Compose-Dateien.

### Lokaler Demo-Nutzer und Beispieldaten

Der Golden-Path-Seed erstellt die synthetischen Demo-Konten nur mit dem
Spring-Profil `golden-path`; ohne Passwort-Override gilt `golden-path-demo`.
Das Profil ist in der Standard-Compose-Konfiguration nicht aktiviert und darf
nicht mit `prod` laufen.

| Benutzer | Persona | Rolle | Hinweis |
|---|---|---|---|
| `tom` | Tom | DEV | Standard-Demo-Nutzer |
| `paul` | Paul | PO | Freigaben als Product Owner |
| `rita` | Rita | REVIEWER | Gate-1-Reviewer |
| `admin` | Admin | RE, Admin | Zugriff auf Konten, Webhooks, Einstellungen, Audit-Log |

Fuer einen lokalen Backend-Start (ohne API-Schluessel, mit eigener Datenbank):

```bash
cd backend
SPRING_PROFILES_ACTIVE=golden-path SPECLAB_DEMO_SEED=true ./mvnw spring-boot:run
```

In PowerShell stattdessen `$env:SPRING_PROFILES_ACTIVE = 'golden-path'` und `$env:SPECLAB_DEMO_SEED = 'true'` setzen
und `.\mvnw.cmd spring-boot:run` ausfuehren. Auf einer frischen Datenbank die
Demo-Tickets und Work Items anlegen:

```bash
bash scripts/demo-data.sh      # Standard: http://localhost:8080, Benutzer tom
```

Das Skript legt fuenf Tickets an und erzeugt daraus zwei Work Items. Es ist
nicht idempotent: ein zweiter Lauf erzeugt weitere Tickets. Danach das Frontend
mit `npm run dev` starten (http://localhost:5173).

Die Screenshots aller Seiten (angemeldet als Demo-Nutzer und Admin) liegen unter
[docs/screenshots/app/](docs/screenshots/app/README.md). Wie die gezeigten
Daten entstanden sind, steht dort.
Diese Zugangsdaten nicht ausserhalb der isolierten lokalen Demo verwenden.

## Tests

```bash
./backend/mvnw verify
cd frontend && npm run lint && npm test && npm run build
```

Playwright-E2E läuft API-gemockt gegen das gebaute Frontend (Details in `CLAUDE.md`). Das Vertragspaket `de.sdlc:sdlc-contracts:2.2.0` liegt vendoriert unter `backend/libs/maven-repo`, sodass lokale Builds und CI auch offline reproduzierbar laufen (`backend/libs/README.md`).

## Dokumentation

- [`docs/README.md`](docs/README.md) – Einstieg; Überblick, Architektur, Datenbank, Entwicklung, Codequalität, API, Roadmap, Betrieb, Befunde
- [`docs/01.1_SDD_Spec_Driven_v10.md`](docs/01.1_SDD_Spec_Driven_v10.md) – der Spec-Driven-Development-Ansatz
- `CLAUDE.md` – Regeln und Befehle für Coding-Agenten
- `TODO.md` – offene Punkte aus der SDLC-Projektübersicht. Umgesetzt sind der Markdown-Export `factory-spec/v1`, der Abschnitt `## Ticket-Plan` und der Import daraus in ACTOR. Eine echte ACTOR-Zustellung mit Laufzeit-Secret und Receipt steht noch aus.
- `docs/ACTOR-HANDOFF-OUTBOX.md` – Runtime-Konfiguration, Relay-/Receipt-Policy und verbleibende ACTOR-Probe

Der Factory-Spec-Export wird von der lokalen Strukturprüfung (`StructuralFactorySpecValidator`) gegen `factory-spec/v1` geprüft. Einen externen Validator gibt es nicht mehr, seit Pontix aus dem Portfolio entfernt wurde (ADR-002, revidiert 12.12.2026).

## Projektdokumente

- `CHANGELOG.md` – Änderungen je Version
- `USE-CASE.md` – Anwendungsfälle
- `WORKFLOW.md` – Ablauf, Gates und offene Punkte

## Einstieg

Für den schnellen Überblick und einen lokalen ersten Start: [INTRODUCTION.md](INTRODUCTION.md).
Die [Architekturübersicht](docs/overview.svg) ergänzt die
[Dokumentationsübersicht](docs/README.md).

![SpecLab-Startseite „Mein Tag“ mit synthetischen Demo-Tickets](docs/screenshots/ui.png)

*Die Aufnahme zeigt das lokale Demo-Konto `admin` mit synthetischen Tickets.*

## Mitwirken und Sicherheit

- **`main` ist geschützt.** Nur der Inhaber `Arnold1307` kann dort pushen oder Pull Requests mergen. Force-Push und Löschen von `main` sind für alle gesperrt.
- **Änderungen von anderen** laufen über einen eigenen Branch oder Fork und einen Pull Request. Zuständig für das Review ist laut [CODEOWNERS](.github/CODEOWNERS) der Inhaber.
- **Keine Geheimnisse ins Repo.** `.env`-Dateien und private Schlüssel sind per `.gitignore` ausgeschlossen; Secret Scanning mit Push Protection ist eingeschaltet.
- **Sicherheitslücken** bitte vertraulich melden: [SECURITY.md](SECURITY.md).

## Engineering-Leitfaden und Agenten

- [Engineering- und Spezifikationsleitfaden](docs/engineering-guide.md)
- [Agent-Anweisungen](AGENTS.md)
- [Skills](.agents/skills/) und [Agents](.agents/agents/)
