# Changelog

Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/). Es gibt noch kein Release-Tag; die Einträge folgen der Git-Historie.

## [Unreleased]

### Added
- Konformitätsprüfungen gegen `de.sdlc:sdlc-contracts:1.0.0`: `FactorySpecContractTest` prüft den generierten Export gegen die kanonischen Schemas und Fixtures (8. November).
- Stabile Kriterien-IDs: Akzeptanzkriterien erhalten eine persistierte Identität (`scenario_key`, `criterion_number`, Migration `V26__scenario_criterion_identity.sql`). `CriterionIdResolver` vergibt `AK-1`, `AK-2`, … auch über veränderte Versionen (4. November).
- Ticket-Plan-Snapshot im Export `factory-spec/v1` im Abschnitt `## Hintergrund` (4. November).

### Removed
- Optionaler Pontix-Validator für den Export (`PontixFactorySpecValidator`, `SPECLAB_PONTIX_VALIDATOR_*`). Pontix wurde aus dem SDLC-Portfolio entfernt (ADR-002, revidiert 12.12.2026); es gilt nur die lokale Strukturprüfung (12. Dezember).

### Changed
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
