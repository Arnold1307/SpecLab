# Changelog

Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/). Es gibt noch kein Release-Tag; die Einträge folgen der Git-Historie.

## [Unreleased]

### Security
- Gates überspringen (`force` beim Stufenwechsel) dürfen nur noch Projekt- und Org-Admins, nie API-Tokens. Bisher konnte das jede angemeldete Person.
- Feature, Ablauf, Werkstatt, Review, Rückfragen, Archiv und Gate-3-Abfrage prüfen die Projektmitgliedschaft (sonst 404). VIEWER lesen nur.
- API-Tokens erreichen nur ihr Projekt und brauchen den passenden Scope. Sie können keine Tokens, Projekte, Mitglieder, Wissenseinträge, Tickets oder Workflow-Vorlagen mehr ändern. Tokens ohne Projekt erreichen keine Projektdaten mehr.
- Webhook-Ziele: auch Provider-NAT (`100.64.0.0/10`), reservierte Bereiche und NAT64-Adressen auf interne Ziele werden abgelehnt.
- SSO-Konten sind an `iss` und `sub` gebunden (Migration `V39`). Gesperrte Konten und fremde Benutzernamen werden abgewiesen; Übernahme lokaler Konten nur mit `SPECLAB_AUTH_LINK_SSO_BY_USERNAME=true`.
- API-Tokens gelten nicht mehr, solange das Konto der erstellenden Person gesperrt ist.
- Gate 2: Nach einem Nachtest müssen alle erneut abnehmen und können das auch. Ein Nachtest ist nur während oder direkt nach der Abnahme möglich.
- Gate-2-Abnahme: Auch Admin-Konten brauchen die Projektrolle QA oder RE. Die Abnahmen eines nicht sichtbaren Items liefern 404.
- Session- und XSRF-Cookie tragen `Secure` (Schalter `SPECLAB_SECURE_COOKIES`, Standard an; lokales http ohne TLS nur mit `false`).
- Kein Standardpasswort mehr für die Datenbank: ohne `SPECLAB_DB_PASSWORD` startet die Anwendung nicht.
- Demo-Konten (`golden-path-demo`) werden nur noch bei explizitem `SPECLAB_DEMO_SEED=true` angelegt (Standard aus, Commit `59aeb6d`).
- `Strict-Transport-Security` (HSTS) in `frontend/nginx.conf` ergänzt (`642673e`) und `SECURITY.md` mit privatem GitHub-Meldeweg angelegt (`c21c47b`).

### Fixed
- `docker-compose.yml` reicht SSO-, Jira-, Webhook- und Tracing-Einstellungen sowie `SPECLAB_SECRET_KEY` an das Backend weiter, `compose.prod.yml` zusätzlich den KI-Anbieter aus `env-prod.example`.

### Changed
- Lizenz von MIT auf „Alle Rechte vorbehalten“ umgestellt (31.12.2026).

### Added
- Rulewright-Verträge für die Board-Regeln (`StageRulesContract`) und Gate 1 (`ApprovalPolicyContract`), geprüft gegen die geltenden Regeln (Gate 1: Reviewer und PO).
- Spec-Übergabe: Nach dem Export `factory-spec/v1` zeigt die Seite Commit-Zeile und Freigaben für den Release-Nachweis zum Kopieren. Das Paket selbst enthält keine Freigebenden; bisher meldete ReleaseProof deshalb auch freigegebene Specs als Lücke.
- Freigabe-Export für ReleaseProof: `GET /api/export/specs/{vid}/approvals` liefert die Gate-1-Freigaben einer freigegebenen Spec-Version als JSON (`ref`, `version`, `by`, `at`), mit denselben Zugriffsregeln wie der factory-spec-Export (API-Token mit Scope `spec:export`). Die Spec-Kennung kommt aus dem Work Item. Neue Schnittstelle `Specs.exportRef`, Modulgrenzen bleiben unverändert (`ModularityTest`). Tests: `ApprovalExportApiTest` (3).
- Produktions-Overlay `compose.prod.yml`, `Caddyfile.prod` (automatisches Let's-Encrypt-TLS + HSTS + Edge-Block für `/actuator/*` und Swagger), `scripts/backup.sh` und Runbook `docs/production-deploy.md` (`32f2c59`).
- MIT-`LICENSE` ergänzt (`92933f1`); PR #37 (`21e80bf`) in `main` gemergt.
- Posteingang (Triage) mit Annehmen, Ablehnen (Grund Pflicht) und Duplikat-Markierung; Tastatur J/K sowie 1/2/3 auf der Seite. Offene Tickets erscheinen nicht auf Board, Mein Tag und Workflow-Board. Migration `V34`, API `/api/triage`, Commits `fc34806`, `0857bef`, `99bff8c`.
- Zyklen (Iterationen) mit Planung, Start, Abschluss und Übernahme offener Tickets in den nächsten geplanten Zyklus. Fortschritt: fertig zählt voll, in Umsetzung 25 %. Migration `V35`, API `/api/cycles`, Commits `efcb9ed`, `ec6ff17`.
- Teilaufgaben (Sub-Issues) im selben Projekt, Panel auf der Ticket-Seite. Teilaufgaben nur im selben Projekt; die Zyklus-Zuordnung wird geprüft (409 bei Konflikt). Migration `V36`, API `/api/sub-issues`, Commits `f665509`, `8c14781`.
- Roadmap-Zeitleiste mit Zyklen-Bändern und Meilensteinen, Fortschritt je Meilenstein (nur fertige Tickets). Migration `V37`, API `/api/roadmap`, Commits `af457ef`, `95ec9fb`.
- Eigene Spaltennamen je Projekt für das Board (Rollen RE, PO, Projektadmin). Standardnamen bleiben, wenn kein Name gesetzt ist. Migration `V38`, API `/api/stage-labels`, Commits `6c6de3e`, `6bc85bd`.
- Mein Tag zeigt Posteingangs-Tickets für RE und PO als Aufgabe (Typ `TRIAGE`) mit Link auf den Posteingang. Commit `bd30956`.
- Frontend: Board-Suche (`?q=`), Listenansicht (`?ansicht=liste`), Sortierung, Taste `/` für die Suche, Taste `C` für ein neues Feature, zuletzt geöffnete Einträge in der Befehlspalette (Commits `572097c`, `e1b1389`, `141ffdf`).
- Transaktionale Outbox `spec_event_outbox` (Migration `V31`), `approved_by` und `self_approved` in `spec.approved`, Health-Indikator `sdlcEvents`, `SenderSchemaContractTest` gegen `sdlc-contracts` 2.2.0 sowie das vendored Maven-Repo `backend/libs/maven-repo` für `de.sdlc:sdlc-contracts:2.2.0` samt `scripts/vendor-contracts.ps1` und `.github/scripts/check-contracts-vendored.sh` (Provenienz: `backend/libs/README.md`, 14. Dezember).
- Konformitätsprüfungen gegen `de.sdlc:sdlc-contracts:1.0.0`: `FactorySpecContractTest` prüft den generierten Export gegen die kanonischen Schemas und Fixtures (8. November).
- Stabile Kriterien-IDs: Akzeptanzkriterien erhalten eine persistierte Identität (`scenario_key`, `criterion_number`, Migration `V26__scenario_criterion_identity.sql`). `CriterionIdResolver` vergibt `AK-1`, `AK-2`, … auch über veränderte Versionen (4. November).
- Ticket-Plan-Snapshot im Export `factory-spec/v1` im Abschnitt `## Hintergrund` (4. November).

### Fixed
- Der Verlauf nennt jede Phase beim Namen. Nach Gate 1 stand dort „null · Gate 1: …“, ebenso bei Demo, Abnahme, Release und Archiv.

### Removed
- Optionaler Pontix-Validator für den Export (`PontixFactorySpecValidator`, `SPECLAB_PONTIX_VALIDATOR_*`). Pontix wurde aus dem SDLC-Portfolio entfernt (ADR-002, revidiert 12.12.2026); es gilt nur die lokale Strukturprüfung (12. Dezember).

### Changed
- Gate 1 blockiert Selbstfreigaben: Autorinnen und Autoren können ihre eigene Spec-Version auch dann nicht freigeben, wenn sie zusätzlich die Rolle Reviewer oder PO haben.
- CI (`backend`, `maven-security`) löst `de.sdlc:sdlc-contracts:2.2.0` über das vendored Repo (`backend/libs/maven-repo`) auf statt über einen privaten GitHub-Checkout (CI komplett grün); Zugriffsschutz für `release-to-prod`, Demo-Start und Zeitachse verschärft; Dependabot-Updates übernommen (`actions/setup-java` v6, Maven-/Frontend-Patch/Minor, `jsdom` 31, `@testing-library/jest-dom` 8; 13./14. Dezember).
- Abhängigkeiten: Die Dependabot-Gruppe npm-Patch/Minor (`30566166d9`) wurde gegen `main` geprüft und gemerged (`1286f23`). `main` behält seine neueren Versionen (u. a. `lucide-react` 1.73, `@playwright/test` 1.65.1, `@testing-library/user-event` 14.6.12, `axe-core` 4.14.1) und TypeScript 5.9.x; der Sprung auf TypeScript 7 ist nicht übernommen. Build, 238 Unit-Tests und Theme-Kontrast grün (27. November).
- ACTOR-Handoff wird nur bei einem gültigen `sdlc-receipt/v1` mit passender `event_id` als angenommen gespeichert; explizite Ablehnungen bleiben sichtbar, ungültige Antworten werden wiederholt.
- Export `factory-spec/v1`: `checksum: sha256:` über den Körper nach dem schließenden Frontmatter. Die Checksum-Zeile selbst geht nicht in den Hash ein (4. November).

### Documentation
- Projektdokumente für SpecLab: `CHANGELOG.md`, `USE-CASE.md`, `WORKFLOW.md` (5. November).
- `TODO.md`: ACTOR hat einen Importer; ob dort der Ticket-Plan ankommt, ist nicht geprüft (5. November).

### Known limits
- Ticket-Plan wird in den Importmodellen nicht übernommen.
- Empfang und Import mit dem realen Zielsystem ACTOR sind nicht durchgängig geprüft.
- Jira-, GitLab- und Wiki-Adapter arbeiten mit lokalen Daten.

## [Stand 2026-10-28]

### Added
- Optionale Pontix-Validierung des Exports (`SPECLAB_PONTIX_VALIDATOR_*`), Vergleich von Spec-Versionen mit Wort-Diff.
- Begründungspflicht beim Einreichen trotz offener Qualitätsbefunde; erklärte Befunde.

### Changed
- Export `factory-spec/v1` als Markdown mit Ziel, Nicht-Zielen, Akzeptanzkriterien, Hintergrund und Audit (27. Oktober).

## [Modernisierung] – 2026-10-25

### Changed
- Spring Boot 4.1.2 / Java 21, gehärtete Login-Drosselung, Security-Smoke-Scans in der CI.
- Abhängigkeiten aktualisiert (Dependabot).

## [Vorläufer] – bis Oktober 2026

### Added
- Features, Workshops, Spec-Dokumente mit Versionen und Qualitätsampel; Gates 1–3; Workflow-Vorlagen; Jira-Adapter mit lokalen Fallbacks; Audit-Log mit Hash-Kette.
