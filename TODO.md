# TODO – SpecLab

Quelle: `C:\Develop\SDLC\Projektuebersicht.docx`, Kapitel 8 und 9. Die Nummern entsprechen der Reihenfolge aus Abschnitt 9.3 (1 = zuerst). Die Einordnung ist eine Einschätzung.

## Vorrang aus Kapitel 8

- [x] Übergabepaket im gemeinsam vereinbarten Markdown-Format `factory-spec/v1` erzeugen. Der Export hat YAML-Frontmatter, Ziel, Nicht-Ziele, Akzeptanzkriterien, Hintergrund, SHA-256-Prüfsumme und Audit-Einträge.
- [x] ~~Pontix-Validator für den Export~~ entfernt am 12.12.2026, weil Pontix aus dem Portfolio entfernt wurde. Es gilt nur die lokale Strukturprüfung.
- [x] Stabile Kriterien-IDs über veränderte Versionen zuordnen; Akzeptanzkriterien erhalten eine persistierte Identität (`scenario_key`, `criterion_number` via Migration `V26__scenario_criterion_identity.sql`) und `CriterionIdResolver` sorgt für versionsstabile IDs (`AK-1`, `AK-2`, ...) auch bei umsortierten oder neu eingefügten Kriterien über Folgebearbeitungen hinweg.
- [x] Ticket-Plan als `## Ticket-Plan` im factory-spec/v1-Export (WS-15). ACTOR legt Kind-Aufgaben daraus an; Vertrag und Parser in `sdlc-contracts` 1.0.0.
- [x] Empfangsbestätigungen definieren und Konformität gegen reales Zielformat prüfen (Vertragspaket `de.sdlc:sdlc-contracts:2.2.0` vendoriert unter `backend/libs/maven-repo`, mit `FactorySpecContractTest` und `sdlc-receipt/v1` eingebunden).

## Offen (Stand 29.12.2026)

- [ ] **Live-Zustellung an ACTOR** (`docs/ACTOR-HANDOFF-OUTBOX.md`) und **Live-Empfang von Lodestar** (`/api/integrations/lodestar/events`) mit echten Laufzeit-Secrets und Receipts abnehmen.
- [ ] **Gate-1-Freigaben & Kriterien-Export** für `ReleaseProof` (`--approvals`) und `Crucible` dokumentiert/ohne Server nutzbar abschließen.
- [ ] **VPS-Go-live:** Echtes `prod`-Deployment mit `compose.prod.yml` bzw. `sdlc-plattform/deploy/vps/` und Live-Gate-3-Abfrage aus Slipway durchführen.
