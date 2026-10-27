# factory-spec/v1 Export – Umsetzungsplan

**Datum:** 2026-10-27 · **Design:** [2026-10-27-speclab-factory-spec-export-design.md](../specs/2026-10-27-speclab-factory-spec-export-design.md)
**Status (2026-10-27):** Markdown-Export gemäß den lokalen Pontix-/Flightdeck-v1-Verträgen, lokale Strukturprüfung, Audit, Session-Endpunkt, Ticket-Plan-Snapshot und Frontend sind umgesetzt. Der JSON-Erstentwurf war mit dem gemeinsamen Vertrag nicht kompatibel. Offene Integrationsarbeiten stehen im Design-Nachtrag und in `TODO.md`.

## Schritte

### 1. Mapper (reine Funktion)
- `spec/application/FactorySpecMapper.java`: `SpecExportService`-Eingaben → Paketmodell (Records).
- Deterministische Serialisierung: feste Feldreihenfolge, sortierte Listen, UTF-8, keine Zeitstempel im Paket.
- Test: `FactorySpecMapperTest` mit Golden File in `backend/src/test/resources/factory-spec/`.

### 2. Validator-Port und fail closed
- `spec/application/FactorySpecValidator.java` (Interface) und `ValidationResult` (Record mit `errors: List<{path, message}>`).
- `spec/application/UnconfiguredFactorySpecValidator.java`: wirft `FactorySpecValidatorUnavailableException` (→ 503).
- Stub-Implementierung nur in Tests (`ScriptedFactorySpecValidator`), keine Abhängigkeit zu Pontix.
- Test: Bean-Auswahl ohne Konfiguration liefert den Unconfigured-Validator.

### 3. Service und Endpunkt
- `spec/application/FactorySpecExportService.java`: `access.check` → Status-Prüfung (`APPROVED`, `SUPERSEDED`) → Mapper → Validator → Hash (SHA-256) → Ergebnis.
- `spec/api/SpecExportController.java`: `GET /api/export/specs/{vid}/factory-spec` (Token) und Session-Variante für das Frontend, Header `X-Factory-Spec-Hash`.
- Fehlerzuordnung exakt nach Tabelle 4.4 im Design (404, 403, 409, 422, 503, 500).

### 4. Audit
- Shared-Events `FactorySpecExported` und `FactorySpecExportRejected` in `shared/events/`.
- `spec` veröffentlicht, `audit` übersetzt in `SPEC_EXPORTED_FACTORY` / `SPEC_EXPORT_REJECTED`.
- Test: `AuditTrailFactorySpecTest` (ein Eintrag je Export, kein Inhalt im Log, Hash-Kette bleibt gültig).

### 5. Zugriffstests
- Erweiterung von `SpecExportAccessTest`: Scope fehlt, Projekt fehlt, fremdes Projekt, falsche Rolle, Status `DRAFT`, `IN_REVIEW`, `ARCHIVED`, `SUPERSEDED` (200).

### 6. Validator-Anbindung (erst nach Frage 1)
- Eine Implementierung von `FactorySpecValidator` je Form (Bibliothek, CLI oder Dienst).
- Konfiguration über `application.yml` (`speclab.factory-spec.validator.*`), nicht aus der DB.
- Test mit dem echten Validator-Artefakt, falls verfügbar; sonst Vertragstest mit Beispielpaketen aus dem Pontix-Repo.

### 7. Frontend
- `frontend/src/features/spec/SpecHandoff.tsx`: Abschnitt „Übergabe an Flightdeck/ACTOR“, Knopf nur bei `APPROVED`/`SUPERSEDED`.
- Zustände: Erfolg (Download), 422 (Fehlerliste), 503 (nicht eingerichtet), 409 (nicht freigegeben).
- Hook in `api/hooks.ts` bzw. typisierte Anfrage; React Query, keine Effekte.
- Tests: `SpecHandoff.test.tsx` mit allen vier Zuständen; axe-Prüfung des Abschnitts in `a11yNewFeatures.test.tsx`.
- Neue API-Typen mit `npm run api:gen` erzeugen (Backend muss laufen).

### 8. Dokumentation
- `docs/06-api-reference.md`: neuer Endpunkt.
- `docs/08-operations.md`: Konfiguration des Validators, Verhalten ohne Konfiguration.
- `CLAUDE.md`: Modulliste/Hinweis nur, falls sich Verantwortlichkeiten ändern.
- `TODO.md`: Punkte 1–2 abhaken, sobald umgesetzt.

## Regressionsszenarien
- Markdown-Export `/api/export/specs/{vid}` und ZIP-Export unverändert (bestehende Tests grün).
- MCP-Lesezugriff liefert dieselben Inhalte wie das Paket (Vergleichstest über `SpecExportService`).
- `SpecService.submit` und Gate-Abläufe unberührt.
- `ModularityTest` grün (keine neuen Modulzyklen).
- Schemamigration: keine nötig; `ProductionFlywayMigrationTest` bleibt grün.

## Prüfungen

Backend (Schritte 1–5):
```bash
./backend/mvnw test -Dtest=FactorySpecMapperTest,FactorySpecExportServiceTest,SpecExportAccessTest,AuditTrailFactorySpecTest,ModularityTest
./backend/mvnw verify
```

Frontend (Schritt 7):
```bash
cd frontend && npx vitest run src/features/spec/SpecHandoff.test.tsx src/__tests__/a11yNewFeatures.test.tsx
cd frontend && npm run lint && npm run build
```

End-to-end (nach Schritt 7): Playwright gegen das gebaute Frontend mit API-Mock, Fall „422 zeigt Fehlerliste, kein Download“.
```bash
cd frontend && npm run e2e
```

Erst melden, wenn alle drei Blöcke grün sind. Schritt 6 nur nach beantworteter Frage 1.

## Abnahme
Die Acceptance Criteria 1–10 aus dem Design. Besonders: Acceptance 3 (503 ohne Validator) und 6 (deterministischer Hash) prüfen, bevor die Anbindung gemerged wird.

## Umsetzungsnachtrag (2026-10-27)

- Umgesetzt: Export, SHA-256-Prüfsumme, Audit, `StructuralFactorySpecValidator`, Token- und Sitzungsendpunkt sowie SpecLab-Frontend.
- Pontix stellt derzeit keinen gemeinsam nutzbaren Validator als Abhängigkeit oder Dienst bereit. SpecLab bildet die sichtbaren strukturellen Regeln lokal nach; die Kriterien-IDs werden noch nicht über veränderte Versionen persistiert.
- Tests laut Abschlusslauf: Backend 720; Frontend 227; Frontend-Lint und Build erfolgreich.
- Der Ticket-Plan-Snapshot steht im Hintergrundabschnitt; Flightdecks Parser übernimmt ihn nicht. ACTOR besitzt noch keinen Importpfad. Siehe `TODO.md`.
