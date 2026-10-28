# TODO – SpecLab

Quelle: `C:\Develop\SDLC\Projektuebersicht.docx`, Kapitel 8 und 9. Die Nummern entsprechen der Reihenfolge aus Abschnitt 9.3 (1 = zuerst). Die Einordnung ist eine Einschätzung.

## Vorrang aus Kapitel 8

- [x] Übergabepaket im gemeinsam vereinbarten Markdown-Format `factory-spec/v1` erzeugen. Der Export hat YAML-Frontmatter, Ziel, Nicht-Ziele, Akzeptanzkriterien, Hintergrund, SHA-256-Prüfsumme und Audit-Einträge.
- [x] Pontix-Validator für den Export verfügbar machen. SpecLab kann ihn über `SPECLAB_PONTIX_VALIDATOR_*` aufrufen; die lokale Prüfung bleibt der Standard, wenn die Verbindung nicht aktiviert ist. Die Deployment-Konfiguration muss URL und separates Pontix-Konto mit Rolle `FACTORY_SPEC_VALIDATOR` setzen.
- [ ] Stabile Kriterien-IDs über veränderte Versionen zuordnen; derzeit werden sie pro Export fortlaufend erzeugt.
- [ ] Ticket-Plan im Importmodell verfügbar machen. SpecLab hängt einen Snapshot im `## Hintergrund` an; Flightdecks Import übernimmt derzeit nur Ziel, Nicht-Ziele und Akzeptanzkriterien, ACTOR hat noch keinen Importer.
- [ ] Empfang und Import mit realen Zielsystemen prüfen: Flightdeck-Import für ein bestehendes Work Item ausführen und ACTOR-Importpfad samt Empfangsbestätigung definieren.
