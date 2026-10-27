# Übergabepaket im Format factory-spec/v1 – Export-Design

**Datum:** 2026-10-27 · **Status:** umgesetzt mit Abweichungen; offizielle Schema- und Zielsystem-Integration offen
**Übergeordnet:** [SDLC-Workflow Welle 5 – Spec-Übergabe](2026-10-20-speclab-sdlc-welle5-uebergabe-design.md), Abschnitt 4.2
**Plan:** [2026-10-27-speclab-naechste-schritte.md](../plans/2026-10-27-speclab-naechste-schritte.md), Phase 1
**Quelle der Priorität:** `TODO.md` (Projektübersicht Kapitel 8 und 9)

Entscheidungen, die ich selbst getroffen habe, sind mit **(meine Wahl)** markiert. Annahmen stehen in Abschnitt 8, offene Fragen in Abschnitt 9. Das Format `factory-spec/v1` selbst ist in diesem Repo **nicht** definiert; dieses Dokument legt kein Schema fest.

## 1. Intention

Eine freigegebene Spec-Version soll als Übergabepaket im Format `factory-spec/v1` vorliegen. SpecLab exportiert inzwischen ein JSON-Paket in diesem Format und prüft dessen interne Struktur. Die Kompatibilität mit dem offiziellen Pontix-Schema sowie der Import in Flightdeck und ACTOR sind noch nicht bestätigt. Zusätzlich gibt es Markdown (`/api/export/specs/{vid}`), ZIP (`/api/specs/{vid}/export`) und MCP-Lesezugriff.

Nutzen: Ein Dev oder QA exportiert eine Version einmal, und das Ziel-Werkzeug übernimmt Anforderungen, Szenarien und Ticket-Plan ohne Handarbeit.

## 2. Ziele

1. `GET /api/export/specs/{vid}/factory-spec` liefert das Paket für eine **freigegebene** Spec-Version als JSON im Format `factory-spec/v1`.
2. Vor der Auslieferung prüft die SpecLab-Strukturprüfung das Paket. Ist es ungültig, kommt kein Paket heraus, sondern die Fehlerliste. Das ersetzt keine Prüfung gegen das offizielle Pontix-Schema.
3. Inhalt und Zugriffsregeln stammen aus **demselben Dienst** wie Markdown und MCP (`SpecExportService`, `SpecExportAccess`). Die drei Wege dürfen sich inhaltlich nicht auseinanderentwickeln.
4. Jeder erfolgreiche Export wird im Audit-Log festgehalten (ohne Paketinhalt, nur Version und Hash).
5. Im Frontend gibt es einen Export-Knopf am `SpecHandoff` mit sichtbarer Validierungsfehlerliste und Prüfsumme.

## 3. Nicht-Ziele

- Kein Schreibzugriff auf Flightdeck, ACTOR oder Jira. Das Paket wird abgeholt, nicht gepusht.
- Kein eigener Ticket-Export aus dem Ticket-Plan in ein anderes Format. Der Ticket-Plan wird Teil des Pakets, falls das Schema ihn vorsieht (Frage 2).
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
- **`FactorySpecValidator`** (Port, Interface in `spec.application`): `ValidationResult validate(String json)`. Die Implementierung hängt vom Ergebnis der offenen Frage 1 ab.
- **Fail closed (meine Wahl):** Ist kein Validator konfiguriert, antwortet der Endpunkt mit **503** und einer klaren Meldung. Es wird nie ungeprüft exportiert. Damit kann Phase 1 gebaut werden, bevor der Validator feststeht.
- Der Validator-Port wird nicht aus dem Frontend oder der Konfiguration in der Datenbank gelesen, nur aus Spring-Konfiguration (**meine Wahl**: Pflicht für eine Prüfung, die vor dem Export läuft).

### 4.4 Endpunkt und Antwort

| Fall | Antwort |
|---|---|
| Gültige, exportierbare Version, Validator bestanden | `200`, `Content-Type: application/json`, Header `X-Factory-Spec-Hash: sha256:<hex>` |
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

1. Das Schema `factory-spec/v1` ist als JSON definiert und stabil. (Falls es YAML oder ein anderes Format ist, ändert sich nur der Serialisierer.)
2. Der Pontix-Validator ist als Java-Bibliothek, CLI oder HTTP-Dienst erreichbar. Die Form entscheidet über die Implementierung des Ports, nicht über das Design.
3. Flightdeck und ACTOR holen das Paket manuell oder über ihren eigenen Import ab. SpecLab ruft sie nicht auf.
4. Das Paketformat deckt Anforderungen, Szenarien, Entscheidungen und Quellen ab. Das Mapping setzt voraus, dass diese Felder im Schema vorkommen (Frage 2).
5. Fehlerformat RFC 9457 wird im Projekt bereits verwendet (zu prüfen).

## 9. Offene Fragen

1. **Validator:** Woher kommt der `FactorySpecValidator` aus Pontix und in welcher Form (Maven-Abhängigkeit, CLI, Dienst)? Ohne Antwort bleibt der Port bei fail closed.
2. **Schema:** Wo liegt die verbindliche Definition von `factory-spec/v1` (Datei, Repo, Link)? Welche Pflichtfelder gibt es, und wie werden Ticket-Plan und Abhängigkeiten abgebildet?
3. **Versionierung:** Was passiert, wenn Flightdeck `factory-spec/v2` verlangt? Soll SpecLab mehrere Versionen gleichzeitig ausgeben?
4. **Wer exportiert:** Nur Dev und QA (wie bisher) oder auch PO und RE für die Übergabe? Bisher ist das in Welle 5 Abschnitt 4.2 festgelegt, aber für `factory-spec` nicht bestätigt.
5. **Empfang:** Wie prüft das Ziel den Empfang (TODO.md, letzter Punkt)? Braucht es einen Rückkanal, z. B. eine Empfangsbestätigung mit Hash?

Bis 1 und 2 beantwortet sind, wird nur der Teil bis zum Validator-Port gebaut (Mapper, Endpunkt mit 503, Frontend-Zustände, Tests).

## 10. Umsetzungsstand (2026-10-27)

Umgesetzt: `FactorySpecMapper`, Paketmodell `FactorySpecDocument`, `FactorySpecValidator`-Port und Standard-Implementierung `StructuralFactorySpecValidator`, Export-Service, Token-Endpunkt `GET /api/export/specs/{vid}/factory-spec`, Sitzungs-Endpunkt `GET /api/specs/{vid}/factory-spec`, Audit-Aktionen `SPEC_EXPORTED_FACTORY` und `SPEC_EXPORT_REJECTED` sowie Export-Schaltfläche im `SpecHandoff`.

Abweichungen und Grenzen:

- **SpecLab-Strukturprüfung statt Pontix-Validator.** Geprüft werden Pflichtfelder, exportierbarer Status (`APPROVED`/`SUPERSEDED`), eindeutige Anforderungsschlüssel, Szenarien und Abhängigkeiten. Das ist keine offizielle Schemaprüfung. Das `503` bleibt für den Fall erhalten, dass ein Validator künftig nicht verfügbar ist.
- **Sitzungszugriff für Browser.** Der Endpunkt nutzt die Leseberechtigung der Work Item wie der ZIP-Export. API-Tokens werden dort mit `403` abgewiesen; sie verwenden den Token-Endpunkt mit Scope `spec:export` und Rolle DEV oder QA.
- **Nicht veröffentlichte oder fremde Versionen liefern 404.** So kann ein Token nicht erkennen, ob ein fremder oder nicht exportierbarer Entwurf existiert.
- **Ablehnungen werden als Ergebnis zurückgegeben, nicht als Exception.** So bleibt der Audit-Eintrag auch bei einem Fehler erhalten.
- **Das Paketmodell ist ein SpecLab-Entwurf.** Das offizielle Schema liegt nicht im Repo. Ticket-Plan-Mapping sowie Import und Empfangsbestätigung in Flightdeck und ACTOR bleiben offen.

### Nachtrag: Schritte 6 und 7

- **Standard-Validator ist die Strukturprüfung (`StructuralFactorySpecValidator`).** Sie prüft Pflichtfelder, Status `APPROVED`/`SUPERSEDED`, eindeutige Anforderungsschlüssel, Szenarien und Abhängigkeiten auf existierende Anforderungen. Sie ist keine offizielle Schemaprüfung. Der Pontix-Validator kann das Bean später ersetzen (Frage 1 ist als optional eingestuft). `UnconfiguredFactorySpecValidator` ist entfallen, weil nichts mehr darauf verweist. Das `503` bleibt für künftige Validatoren erhalten, die „nicht verfügbar“ melden.
- **Sitzungs-Endpunkt `GET /api/specs/{vid}/factory-spec` für die Oberfläche.** Er nutzt dieselbe Leseberechtigung wie der ZIP-Export. Freigegebene und veröffentlichte Versionen werden geliefert, andere wie bisher mit 404. API-Token werden hier abgewiesen (403), damit die DEV/QA-Regel des Token-Pfads nicht umgangen wird. Damit ist Frage 4 für den Browser beantwortet: derselbe Kreis wie beim ZIP-Export.
- **Frontend:** `SpecHandoff` zeigt bei freigegebenen Versionen den Knopf „Paket erzeugen“. Erfolg zeigt die Prüfsumme, 422 die Fehlerliste mit Pfaden, 503 die Meldung. Ein Download erfolgt nur bei Erfolg.

Die Implementierung wurde mit 720 Backend-Tests sowie 227 Frontend-Tests geprüft; Frontend-Lint und Build waren erfolgreich.
