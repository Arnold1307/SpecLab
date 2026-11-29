# SpecLab

Arbeitsplatz für KI-gestütztes Spec-Driven Development. Requirements Engineers, POs und BAs erarbeiten Spezifikationen gemeinsam mit Claude: SpecLab stellt Rückfragen, deckt Lücken und Widersprüche auf, bewertet die Qualität und führt die Spec durch Review und drei Gates (Freigabe, Abnahme, Release) bis zum Ticket-Plan.

**Stand 26.10.2026:** Modernisierung gemergt (25.10.). Neu: Begründungspflicht beim Einreichen trotz offener Qualitätsbefunde, erklärte Befunde, Versionsvergleich von Specs, Projektsuche mit Tastaturnavigation, gehärtete Login-Drosselung und Security-Smoke-Scans in der CI.

## Funktionen

- Features und Work Items, Workshops, Spec-Dokumente mit Versionen und Qualitätsampel
- Review, Gate 1 (Freigabe), Gate 2 (Abnahme), Gate 3 (Release) mit Workflow-Vorlagen (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`), Eskalation und Benachrichtigungen
- Ticket-Plan aus der Spec, Jira-Synchronisation in beide Richtungen (lokale Fallback-Adapter ohne Jira)
- Export `factory-spec/v1` schreibt `checksum: sha256:` über den Rumpf nach dem schließenden Frontmatter, UTF-8 und `\n`. Die Zeile selbst liegt im Frontmatter und geht nicht in den Hash ein. Ziel und Ticket-Plan ändern ihn, ein geänderter Titel nicht.
- Projekt-Wissensbasis mit Vorschlägen (annehmen/ablehnen), Spec-Retro schlägt Wissenseinträge vor
- Projekte mit Rollen (PO/BA/RE/DEV/QA/VIEWER), IdP-Gruppen-Mapping, API-Token-Scopes
- Hash-verketteter Audit-Log mit Prüfung und Export, Aufbewahrungsjob, verschlüsselte Einstellungen
- Board, Zeitachse, „Mein Tag“

## Technik

Spring Boot 4.1.2 / Java 21, Spring Modulith, Spring AI (Anthropic), Spring Security mit Session-Login (Spring Session JDBC), PostgreSQL mit Flyway · React 19, TypeScript, Vite, Tailwind · Vitest, Playwright · Docker Compose mit Nginx als einzigem öffentlichen Eingang · GitHub Actions

## Start

Docker Desktop muss laufen.

```bash
cp .env.example .env                       # einmalig: DB-Zugangsdaten; Compose bricht ohne sie ab
docker compose up -d db
cd backend && ANTHROPIC_API_KEY=sk-... ./mvnw spring-boot:run   # http://localhost:8080
cd frontend && npm install && npm run dev                        # http://localhost:5173
```

Das Backend verlangt im Produktivmodus einen gültigen `ANTHROPIC_API_KEY` und startet sonst nicht.

### Alles in Containern

```bash
ANTHROPIC_API_KEY=sk-... docker compose up -d --build   # http://localhost:8081
```

Betriebsarten, Umgebungsvariablen, Backups und Health-Probes: [`docs/08-operations.md`](docs/08-operations.md).

## Anmeldung

Jede `/api/**`-Route außer den Auth-Endpunkten verlangt eine Sitzung (Cookie), sonst `401`.

- Ein erstes Admin-Konto entsteht beim Start über Umgebungsvariablen:
  - `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` – Benutzername (ohne diese Variable wird kein Konto angelegt)
  - `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` – Passwort, mindestens 10 Zeichen
  - `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` – Persona-ID; fehlt die Persona, wird sie mit Rolle `RE` angelegt
- Weitere Konten legt ein Admin über `/api/admin/users` an ([`docs/06-api-reference.md`](docs/06-api-reference.md)).

## Tests

```bash
./backend/mvnw verify
cd frontend && npm run lint && npm test && npm run build
```

Playwright-E2E läuft API-gemockt gegen das gebaute Frontend (Details in `CLAUDE.md`).

## Dokumentation

- [`docs/README.md`](docs/README.md) – Einstieg; Überblick, Architektur, Datenbank, Entwicklung, Codequalität, API, Roadmap, Betrieb, Befunde
- [`docs/01.1_SDD_Spec_Driven_v10.md`](docs/01.1_SDD_Spec_Driven_v10.md) – der Spec-Driven-Development-Ansatz
- `CLAUDE.md` – Regeln und Befehle für Coding-Agenten
- `TODO.md` – offene Punkte aus der SDLC-Projektübersicht. Umgesetzt sind der Markdown-Export `factory-spec/v1`, der Abschnitt `## Ticket-Plan` und der Import daraus in ACTOR. Eine echte ACTOR-Zustellung mit Laufzeit-Secret und Receipt steht noch aus.
- `docs/ACTOR-HANDOFF-OUTBOX.md` – Runtime-Konfiguration, Relay-/Receipt-Policy und verbleibende ACTOR-Probe

Der Factory-Spec-Export nutzt standardmäßig die lokale Strukturprüfung. Für die gemeinsame Pontix-Prüfung kann `SPECLAB_PONTIX_VALIDATOR_ENABLED=true` gesetzt werden; erforderlich sind `SPECLAB_PONTIX_VALIDATOR_BASE_URL`, `SPECLAB_PONTIX_VALIDATOR_USERNAME` und `SPECLAB_PONTIX_VALIDATOR_PASSWORD`. Pontix benötigt dafür das optionale Maschinenkonto mit Rolle `FACTORY_SPEC_VALIDATOR`, das ausschließlich den Prüf-Endpunkt aufrufen darf (`SECURITY_SPECLAB_VALIDATOR_PASSWORD`). Netzwerk- oder Authentifizierungsfehler blockieren den Export.

## Projektdokumente

- `CHANGELOG.md` – Änderungen je Version
- `USE-CASE.md` – Anwendungsfälle
- `WORKFLOW.md` – Ablauf, Gates und offene Punkte
