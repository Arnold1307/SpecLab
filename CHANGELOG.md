# Changelog

Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/). Es gibt noch kein Release-Tag; die Einträge folgen der Git-Historie.

## [Unreleased]

### Added
- Konformitätsprüfungen gegen `de.sdlc:sdlc-contracts:1.0.0`: `FactorySpecContractTest` prüft den generierten Export gegen die kanonischen Schemas und Fixtures (8. November).
- Stabile Kriterien-IDs: Akzeptanzkriterien erhalten eine persistierte Identität (`scenario_key`, `criterion_number`, Migration `V26__scenario_criterion_identity.sql`). `CriterionIdResolver` vergibt `AK-1`, `AK-2`, … auch über veränderte Versionen (4. November).
- Ticket-Plan-Snapshot im Export `factory-spec/v1` im Abschnitt `## Hintergrund` (4. November).

### Changed
- ACTOR-Handoff wird nur bei einem gültigen `sdlc-receipt/v1` mit passender `event_id` als angenommen gespeichert; explizite Ablehnungen bleiben sichtbar, ungültige Antworten werden wiederholt.
- Export `factory-spec/v1`: `checksum: sha256:` über den Körper nach dem schließenden Frontmatter. Die Checksum-Zeile selbst geht nicht in den Hash ein (4. November).

### Documentation
- Projektdokumente für SpecLab: `CHANGELOG.md`, `USE-CASE.md`, `WORKFLOW.md` (5. November).
- `TODO.md`: ACTOR hat einen Importer; ob dort der Ticket-Plan ankommt, ist nicht geprüft (5. November).

### Known limits
- Ticket-Plan wird in den Importmodellen nicht übernommen.
- Empfang und Import mit realen Zielsystemen (ACTOR, Pontix) sind nicht durchgängig geprüft.
- Jira-, GitLab- und OpenWiki-Adapter arbeiten mit lokalen Daten.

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
