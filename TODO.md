# TODO – SpecLab

Quelle: `C:\Develop\SDLC\Projektuebersicht.docx`, Kapitel 8 und 9. Die Nummern entsprechen der Reihenfolge aus Abschnitt 9.3 (1 = zuerst). Die Einordnung ist eine Einschätzung.

## Vorrang aus Kapitel 8

- [x] Übergabepaket im gemeinsam vereinbarten Markdown-Format `factory-spec/v1` erzeugen. Der Export hat YAML-Frontmatter, Ziel, Nicht-Ziele, Akzeptanzkriterien, Hintergrund, SHA-256-Prüfsumme und Audit-Einträge.
- [x] Pontix-Validator für den Export verfügbar machen. SpecLab kann ihn über `SPECLAB_PONTIX_VALIDATOR_*` aufrufen; die lokale Prüfung bleibt der Standard, wenn die Verbindung nicht aktiviert ist. Die Deployment-Konfiguration muss URL und separates Pontix-Konto mit Rolle `FACTORY_SPEC_VALIDATOR` setzen.
- [x] Stabile Kriterien-IDs über veränderte Versionen zuordnen; Akzeptanzkriterien erhalten eine persistierte Identität (`scenario_key`, `criterion_number` via Migration `V26__scenario_criterion_identity.sql`) und `CriterionIdResolver` sorgt für versionsstabile IDs (`AK-1`, `AK-2`, ...) auch bei umsortierten oder neu eingefügten Kriterien über Folgebearbeitungen hinweg.
- [ ] Ticket-Plan in den Importmodellen verfügbar machen. SpecLab hängt einen Snapshot im `## Hintergrund` an; aktuelle Importe übernehmen nur Ziel, Nicht-Ziele und Akzeptanzkriterien. ACTOR hat seit 4. November einen Importer; ob dort der Ticket-Plan ankommt, ist nicht geprüft.
- [x] Empfangsbestätigungen definieren und Konformität gegen reales Zielformat prüfen (Vertragspaket `de.sdlc:sdlc-contracts:1.0.0` mit `FactorySpecContractTest` und `sdlc-receipt/v1` eingebunden).
