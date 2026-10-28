# Übergabepaket im Format factory-spec/v1 – Export-Design

**Datum:** 2026-10-27 · **Status:** umgesetzt mit Abweichungen; offizielle Schema- und Zielsystem-Integration offen
**Übergeordnet:** [SDLC-Workflow Welle 5 – Spec-Übergabe](2026-10-20-speclab-sdlc-welle5-uebergabe-design.md), Abschnitt 4.2
**Quelle der Priorität:** `TODO.md` (Projektübersicht Kapitel 8 und 9)

Entscheidungen, die ich selbst getroffen habe, sind mit **(meine Wahl)** markiert. Der gemeinsame Vertrag ist Markdown mit YAML-Frontmatter; Referenzen sind Pontix `docs/superpowers/specs/2026-10-15-factory-anbindung-design.md` und Flightdeck `docs/factory/specs/2026-10-15-factory-conventions-spec-format-design.md`. Ein JSON-Schema gibt es dafür nicht.

## 1. Intention

Eine freigegebene Spec-Version soll als Übergabepaket im gemeinsamen Markdown-Format `factory-spec/v1` vorliegen. SpecLab exportiert inzwischen YAML-Frontmatter sowie Ziel, Nicht-Ziele, Akzeptanzkriterien und Hintergrund. Die Strukturprüfung folgt den vorhandenen Regeln aus Pontix und dem Flightdeck-Parser. Der reale Import wurde noch nicht ausgeführt.

Nutzen: Ein Dev oder QA exportiert eine Version einmal. Flightdeck kann Ziel, Nicht-Ziele und Akzeptanzkriterien als Spec-Entwurf übernehmen. Weitere SpecLab-Details und der Ticket-Plan stehen im Hintergrundabschnitt; Flightdecks aktueller Import übernimmt diesen Abschnitt nicht in seine Spec-Daten.

## 2. Ziele

1. `GET /api/export/specs/{vid}/factory-spec` liefert das Paket für eine **freigegebene** Spec-Version als Markdown im Format `factory-spec/v1`.
2. Vor der Auslieferung prüft die SpecLab-Strukturprüfung Frontmatter, Pflichtabschnitte, Kriterien und Feldlängen. Ist das Dokument ungültig, wird es nicht ausgeliefert.
3. Inhalt und Zugriffsregeln stammen aus **demselben Dienst** wie Markdown und MCP (`SpecExportService`, `SpecExportAccess`). Die drei Wege dürfen sich inhaltlich nicht auseinanderentwickeln.
4. Jeder erfolgreiche Export wird im Audit-Log festgehalten (ohne Paketinhalt, nur Version und Hash).
5. Im Frontend gibt es einen Export-Knopf am `SpecHandoff` mit sichtbarer Validierungsfehlerliste und Prüfsumme.

## 3. Nicht-Ziele

- Kein Schreibzugriff auf Flightdeck, ACTOR oder Jira. Das Paket wird abgeholt, nicht gepusht.
- Kein eigener Import-Client. Der Ticket-Plan wird als menschenlesbarer Snapshot in `## Hintergrund` mitgegeben; ein Zielsystem kann ihn nur strukturiert übernehmen, wenn sein Importvertrag das unterstützt.
- Keine Änderung am Markdown-Export und am MCP-Protokoll.
- Keine Migration. Das Paket wird on-the-fly aus den bestehenden Tabellen erzeugt.
- Keine Übergabe von Entwürfe oder Versionen in Prüfung (wie Welle 5, Abschnitt 4.2).

## 4. Entscheidungen

### 4.1 Zugriff

- **Gleiche Regeln wie der bestehende Export.** `SpecExportAccess.check(...)` entscheidet über Token, Projekt, Rolle und Sichtbarkeit (**meine Wahl**: keine eigene Rechteprüfung im neuen Pfad).
- Token braucht den Scope `spec:export`, Rolle Dev oder QA im Projekt der Version (Welle 5, Abschnitt 4.2).
- Fremde oder nicht exportierbare Versionen liefern **404**, nicht 403 (bestehende Konvention in `SpecExportAccess`).
- Zusätzlich für die Browser-Oberfläche: dieselbe Prüfung über die Sitzung, Rolle Dev, QA, PO oder BA im Projekt.

### 4.2 Versionsstatus

- Exportierbar: `APPROVED` (wie bestehend). `SUPERSEDED` ist exportierbar, das Paket trägt dann `status: "superseded"` und einen Verweis auf die aktuelle Version (**meine Wahl**, Welle 5 Abschnitt 4.2).
- Nicht exportierbar: `DRAFT`, `IN_REVIEW`, `ARCHIVED` (**meine Wahl**: Archiv ist Historie, kein Übergabeziel).

### 4.3 Aufbau: Mapper plus Validator-Port

- **`FactorySpecMapper`** (Paket `spec.application`): wandelt `SpecExportService`-Eingaben in das Paketmodell. Reine Funktion, ohne I/O, testbar mit Golden Files.
- **`FactorySpecValidator`** (Port, Interface in `spec.application`): prüft den Factory-Spec-v1-Markdowntext. Die SpecLab-Implementierung folgt den vorhandenen Regeln aus Pontix und Flightdeck, ist aber noch keine gemeinsam genutzte Laufzeit-Abhängigkeit.
- **Fail closed (meine Wahl):** Ist kein Validator konfiguriert, antwortet der Endpunkt mit **503** und einer klaren Meldung. Es wird nie ungeprüft exportiert. Damit kann Phase 1 gebaut werden, bevor der Validator feststeht.
- Der Validator-Port wird nicht aus dem Frontend oder der Konfiguration in der Datenbank gelesen, nur aus Spring-Konfiguration (**meine Wahl**: Pflicht für eine Prüfung, die vor dem Export läuft).

### 4.4 Endpunkt und Antwort

| Fall | Antwort |
|---|---|
| Gültige, exportierbare Version, Validator bestanden | `200`, `Content-Type: text/markdown;charset=UTF-8`, Anhang `.factory-spec.md`, Header `X-Factory-Spec-Hash: sha256:<hex>` |
| Version fehlt oder fremd | `404` |
| Kein Token-Scope, falsche Rolle | `403` (nur nach bestandenem Lookup-Schutz, wie bestehend) |
| Status nicht exportierbar (`DRAFT`, `IN_REVIEW`, `ARCHIVED`) | `409`, Problem-Detail mit Status |
| Validator lehnt ab | `422`, Problem-Detail mit `errors: [{path, message}]`, **kein** Paket |
| Validator nicht konfiguriert | `503`, Problem-Detail `factory-spec-validator-unavailable` |
| Mapping-Fehler (interner Fehler) | `500`, keine Teilinhalte |

Fehlerformat: RFC 9457 Problem-Detail, wie bestehende Fehler in `shared` (**Annahme**, zu prüfen).

### 4.5 Audit

- Neue Aktion `SPEC_EXPORTED_FACTORY` (**meine Wahl**: eigene Aktion, damit sie vom Markdown-Export unterscheidbar bleibt).
- Inhalt: Spec-Version-ID, Versionsnummer, Hash des Pakets, Persona oder Token-ID. **Kein** Paketinhalt im Log.
- Nur bei `200` auditieren. Abgelehnte Exporte (422/503) werden **als eigene Aktion** `SPEC_EXPORT_REJECTED` mit Grund protokolliert (**meine Wahl**), damit Validierungsprobleme nachvollziehbar sind.
- Audit läuft über ein Shared-Event, wie die Begründungspflicht in `spec` (`docs/09-…`, Architektur-Fix): `spec` veröffentlicht, `audit` übersetzt. Kein direkter Modulaufruf.

### 4.6 Frontend

- Am bestehenden `SpecHandoff` (`features/spec/SpecHandoff.tsx`) ein Abschnitt „Übergabe an Flightdeck/ACTOR“ mit Knopf **„Paket erzeugen und herunterladen“** (**meine Wahl**: Download, kein Direktversand).
- Bei 422: Liste der Validierungsfehler mit Pfad und Meldung, kein Download.
- Bei 503: Hinweis „Der Validator ist für diese Installation nicht eingerichtet“ (kein Fehlerbild, sondern Zustand).
- Bei 409: Hinweis, dass nur freigegebene Versionen übergeben werden.
- Knopf nur sichtbar, wenn die Version `APPROVED` oder `SUPERSEDED` ist.
- Keine Anzeige des Hashs als Pflicht; er steht im Header und im Audit.

## 5. Modulzuordnung

| Modul | Änderung |
|---|---|
| `spec` | Mapper, Port, Endpunkt, Event-Veröffentlichung, Tests |
| `audit` | Übersetzung der neuen Events in Audit-Einträge |
| `identity` / `access` | keine Änderung (Token-Scope existiert) |
| `shared` | nur, falls ein Problem-Detail-Typ fehlt (zu prüfen) |
| `frontend/features/spec` | Export-Abschnitt im `SpecHandoff` |

Abhängigkeiten nur über öffentliche Schnittstellen. `ModularityTest` bleibt grün.

## 6. Acceptance Criteria

1. Eine freigegebene Version liefert bei bestandenem Validator ein Paket, das gegen das Schema validiert.
2. Ein ungültiges Paket liefert **keine** Inhalte, sondern `422` mit Fehlerliste.
3. Ohne konfigurierten Validator liefert der Endpunkt **503** und niemals ein ungeprüftes Paket.
4. `DRAFT`, `IN_REVIEW` und `ARCHIVED` ergeben `409`; `SUPERSEDED` ergibt `200` mit Statuskennzeichen.
5. Ein Token ohne `spec:export`, ohne Projekt oder aus einem anderen Projekt erhält `404` bzw. `403` wie der bestehende Export.
6. Zwei Exporte derselben Version liefern denselben Hash (deterministische Serialisierung).
7. Ein Export erzeugt genau einen Audit-Eintrag `SPEC_EXPORTED_FACTORY`; ein abgelehnter Export `SPEC_EXPORT_REJECTED`.
8. Inhalte von Markdown-Export, ZIP-Export und Paket stammen aus `SpecExportService` und stimmen für Titel, Anforderungen, Szenarien und Quellen überein (Vergleichstest).
9. Das Frontend zeigt bei 422 die Fehlerliste und startet keinen Download.
10. Es gibt keinen Schreibzugriff auf externe Systeme.

## 7. Verifikation

Siehe Plan, Abschnitt „Prüfungen“. Kurz: Golden-File-Test des Mappers, Validator-Stub mit bestanden/abgelehnt, Zugriffstests analog `SpecExportAccessTest`, Frontend-Test der drei Fehlerzustände, `ModularityTest`.

## 8. Annahmen

1. Das Format ist Markdown mit YAML-Frontmatter, `## Ziel`, `## Nicht-Ziele`, `## Akzeptanzkriterien` und `## Hintergrund`.
2. Pontix und Flightdeck besitzen derzeit getrennte Validator-Implementierungen. SpecLab bildet die gemeinsamen strukturellen Regeln lokal nach; eine gemeinsam nutzbare Abhängigkeit muss noch bereitgestellt werden.
3. Flightdeck und ACTOR holen das Paket manuell oder über ihren eigenen Import ab. SpecLab ruft sie nicht auf.
4. Der v1-Import in Flightdeck speichert Ziel, Nicht-Ziele und Kriterien, nicht den Hintergrundabschnitt. Requirements, Quellen, Entscheidungen und Ticket-Plan bleiben dort derzeit lesbarer Kontext, kein importiertes Datenmodell.
5. Fehlerformat RFC 9457 wird im Projekt bereits verwendet (zu prüfen).

## 9. Offene Fragen

1. **Validator-Verteilung:** Pontix stellt einen HTTP-Prüfdienst bereit, den SpecLab optional aufruft; eine gemeinsam genutzte Bibliothek gibt es nicht. Soll die Verbindung in einer späteren Deployment-Stufe verpflichtend werden?
2. **Stabile Kriterien-IDs:** Wie werden IDs bei geänderten Specs erhalten? SpecLab nummeriert derzeit die Szenarien pro Export fortlaufend; eine dauerhafte Zuordnung fehlt.
3. **Versionierung:** Was passiert, wenn Flightdeck `factory-spec/v2` verlangt? Soll SpecLab mehrere Versionen gleichzeitig ausgeben?
4. **Wer exportiert:** Token-Export bleibt DEV/QA; der Browser-Endpunkt nutzt die Work-Item-Leseberechtigung wie ZIP. Diese Entscheidung ist umgesetzt.
5. **Empfang:** Wie prüft das Ziel den Empfang (TODO.md, letzter Punkt)? Braucht es einen Rückkanal, z. B. eine Empfangsbestätigung mit Hash?

Die Kernformat-Frage ist beantwortet. Offen bleiben Validator-Verteilung, stabile Kriterien-IDs und die Datenübernahme im Zielsystem.

## 10. Umsetzungsstand (2026-10-27)

Umgesetzt: Markdown-Renderer für `factory-spec/v1`, Paketmodell `FactorySpecDocument`, `FactorySpecValidator`-Port mit `StructuralFactorySpecValidator`, Export-Service, Token-Endpunkt `GET /api/export/specs/{vid}/factory-spec`, Sitzungs-Endpunkt `GET /api/specs/{vid}/factory-spec`, Audit-Aktionen `SPEC_EXPORTED_FACTORY` und `SPEC_EXPORT_REJECTED`, Ticket-Plan-Snapshot im Hintergrundabschnitt und Export-Schaltfläche im `SpecHandoff`. Optional kann `PontixFactorySpecValidator` die gerenderte Markdown-Datei über `POST /api/jira/superpowers/factory-spec/validate` prüfen. Die Verbindung wird mit `SPECLAB_PONTIX_VALIDATOR_ENABLED`, `SPECLAB_PONTIX_VALIDATOR_BASE_URL`, `SPECLAB_PONTIX_VALIDATOR_USERNAME` und `SPECLAB_PONTIX_VALIDATOR_PASSWORD` konfiguriert; in Pontix ist dafür ein separates Konto mit Rolle `FACTORY_SPEC_VALIDATOR` erforderlich. Bei aktivierter Verbindung blockieren Netz-, Authentifizierungs- und Validatorfehler den Export. Die lokale Strukturprüfung bleibt der Standard, wenn die Verbindung deaktiviert ist.

Abweichungen und Grenzen:

- **Lokale Strukturprüfung plus optionaler Pontix-Dienst.** Standardmäßig prüft SpecLab lokal. Mit `SPECLAB_PONTIX_VALIDATOR_ENABLED=true` sendet es das gerenderte Markdown an Pontix; die Pontix-Antwort ist dann maßgeblich. Verbindungs-, Authentifizierungs- und Validatorfehler blockieren den Export. Die HTTP-Verbindung nutzt Basic Auth, CSRF-Cookie-Priming über `/api/auth/me` und begrenzte Connect-/Read-Timeouts.
- **Sitzungszugriff für Browser.** Der Endpunkt nutzt die Leseberechtigung der Work Item wie der ZIP-Export. API-Tokens werden dort mit `403` abgewiesen; sie verwenden den Token-Endpunkt mit Scope `spec:export` und Rolle DEV oder QA.
- **Nicht veröffentlichte oder fremde Versionen liefern 404.** So kann ein Token nicht erkennen, ob ein fremder oder nicht exportierbarer Entwurf existiert.
- **Ablehnungen werden als Ergebnis zurückgegeben, nicht als Exception.** So bleibt der Audit-Eintrag auch bei einem Fehler erhalten.
- **Kriterien-IDs und Datenumfang.** IDs werden pro Export in Requirement-/Szenario-Reihenfolge als `AK-1` usw. erzeugt, aber nicht versionsübergreifend gespeichert. Der Ticket-Plan erscheint im Hintergrund, den Flightdecks Importmodell nicht übernimmt.
- **Zielsysteme.** Flightdeck besitzt einen Markdown-Importer, ACTOR noch keinen. Import und Empfangsbestätigung sind noch nicht Ende-zu-Ende geprüft.

### Verifikation

Vor dem Wechsel von JSON zu Markdown waren 720 Backend-Tests, 227 Frontend-Tests, Frontend-Lint und Build grün. Die aktuelle Markdown-Umstellung braucht einen neuen Lauf vor dem Merge.
