# SDLC-Workflow Welle 6 – Spec-Retro (Welle-Design)

**Datum:** 2026-10-21 · **Status:** Entwurf, wartet auf Freigabe
**Übergeordnet:** [KI-gestützte Spezifikationsarbeit](2026-10-18-speclab-ki-sdlc-workflow-design.md), Abschnitt 8, Punkt 6 und Abschnitt 6.4 (Retro)
**Baut auf:** Welle 3 (Wissensbasis mit Vorschlägen), Welle 5 (Rückfragen zur Spec, `4a446d8`)

Der User hat die Richtung bestätigt und die Details mir überlassen. Entscheidungen, die ich selbst getroffen habe, sind mit **(meine Wahl)** markiert. Alles andere stammt aus der übergeordneten Spec oder aus dem Gespräch.

## 1. Intention

Die Arbeit an einer Spec hinterlässt eine Spur: Fragen in der Werkstatt, mehrere Spec-Versionen, Review-Kommentare, verlangte Änderungen und die Rückfragen der Entwickler nach der Freigabe. In dieser Spur steckt, was beim nächsten Mal besser laufen sollte, zum Beispiel ein Begriff, der nicht definiert war, oder eine Entscheidung, die erst spät fiel. Heute geht dieses Wissen verloren.

Die Retro liest diese Spur, benennt die Lücken mit Beleg und schlägt Einträge für die Wissensbasis vor. Ziel sind bessere Anforderungen und besserer Kontext für künftige Specs. Nichts ändert sich, bevor ein Mensch zustimmt.

## 2. Ziele

1. Eine Person startet für einen Arbeitspunkt eine Retro. Die KI liefert eine kurze Liste von Befunden.
2. Jeder Befund verweist auf mindestens ein konkretes Ereignis der Spur. Befunde ohne gültigen Verweis werden verworfen.
3. Befunde können einen Vorschlag für die Wissensbasis tragen (Glossar, Entscheidung, Standard, Erkenntnis). Der Vorschlag landet in der bestehenden Vorschlagsliste und fließt erst nach Annahme in Prompts ein.
4. Externe Rückmeldungen (zum Beispiel ein Fehlerbericht aus dem Betrieb) können beim Start als Text mitgegeben werden und zählen als Ereignisse der Spur.
5. Retros bleiben am Arbeitspunkt sichtbar, mit Befunden, Verweisen und dem Stand ihrer Vorschläge.

## 3. Nicht-Ziele

- **Keine Retro für ein ganzes Release** in dieser Welle. Die Retro bezieht sich auf genau einen Arbeitspunkt (**meine Wahl**: ein Release bündelt mehrere Arbeitspunkte; das ist ein eigener Schritt, wenn die Ticket-Retro sich bewährt hat).
- Kein automatischer Start. Eine Retro entsteht nur auf Klick.
- Keine Änderung an Spec-Versionen, Tickets, Prompts oder Code. Vorschläge für Spec-Prompts aus der übergeordneten Spec sind nicht Teil dieser Welle (**meine Wahl**: Prompts sind Teil des Codes; eine Änderung läuft über den normalen Entwicklungsweg).
- Kein Einsammeln lokaler Agent-Sitzungen und kein Import aus Jira. Externe Rückmeldungen kommen nur als von Hand eingefügter Text (übergeordnete Spec §6.4).
- Kein direktes Ändern akzeptierten Wissens. Die Retro erzeugt nur Vorschläge.

## 4. Anti-Ziele

Die Welle ist gescheitert, auch wenn sie technisch läuft, wenn:

- ein Vorschlag ohne Zustimmung in den KI-Kontext gelangt,
- Befunde erscheinen, die sich nicht auf ein Ereignis der Spur zurückführen lassen (erfundene Belege),
- die Retro allgemeine Ratschläge liefert („mehr Tests schreiben“) statt konkreter Lücken dieses Arbeitspunkts.

## 5. Entscheidungen

### 5.1 Wer und wann

- **Rollen:** Alle Projektmitglieder mit Rolle PO, BA, RE, DEV oder QA dürfen eine Retro starten; VIEWER nicht (übergeordnete Spec §6.5, Tabelle). Abschnitt 6.4 nennt nur PO, BA und Dev; ich folge der Tabelle, weil sie die spätere und genauere Angabe ist (**meine Wahl**). Geprüft über `ProjectAccess` des Projekts des Arbeitspunkts. Die Person kommt aus der Sitzung (`CurrentPersona`), nie aus der Anfrage.
- **Zeitpunkt:** Eine Retro ist möglich, sobald der Arbeitspunkt mindestens eine Spec-Version mit Status `APPROVED` hat (**meine Wahl**: vorher gibt es weder Rückfragen noch eine abgeschlossene Spec, aus der man lernen kann). `SUPERSEDED` zählt nicht: im Code entsteht dieser Status nur, wenn ein Review Änderungen verlangt hat (`supersedeAfterChanges`); eine solche Version war nie freigegeben. Sonst Ablehnung mit verständlicher Meldung (409).
- **Wiederholung:** Eine Retro kann beliebig oft gestartet werden, etwa nach weiteren Rückfragen oder nach dem Release. Jeder Lauf wird gespeichert; frühere Läufe bleiben sichtbar (**meine Wahl**).
- **Annahme der Vorschläge:** unverändert nach den bestehenden Regeln der Wissensbasis (Kuratoren; DEV nur `STANDARD` und `DECISION`).

### 5.2 Die Spur

Neues Modul `retro` (**meine Wahl**: eigenes Modul, weil die Retro aus vielen Modulen liest und keinem gehört). Es liest nur über öffentliche Wurzelpakete; `ModularityTest` bleibt grün.

Die Spur besteht aus Ereignissen. Jedes Ereignis hat einen Verweis der Form `<art>:<id>`, einen Zeitpunkt, die Person und den Inhalt. Die Retro liest:

| Art | Quelle | Verweis | Nötige Erweiterung |
|---|---|---|---|
| `workshop` | Werkstatt-Austausch (Frage, Antwort) | Nachrichten-ID | `WorkshopExchange` bekommt die Nachrichten-ID |
| `decision` | Werkstatt-Entscheidungen und offene Punkte | Entscheidungs-ID | keine (`DecisionView` hat die ID) |
| `spec` | Spec-Versionen mit Status und Änderung gegenüber der Vorversion | Versions-ID | keine für den Inhalt (`Specs.renderedMarkdown`); die Änderung berechnet das Modul `retro` selbst |
| `review` | Review-Kommentare und Review-Urteile mit Kommentar | Kommentar- bzw. Urteils-ID | neue lesende Methode in `Reviews`; `ApprovalView` bekommt die ID |
| `gate1` | Gate-1-Freigaben mit Rolle und Kommentar (Modul `approval`) | Freigabe-ID | neue lesende Methode in `Gate1Approvals` |
| `change` | verlangte Änderungen an einer Version (`changes_requested`) | Versions-ID | über die Spec-Versionen enthalten |
| `question` | Rückfragen zur Spec (Welle 5) mit Antwort | Rückfrage-ID | neue lesende Methode in `Specs` |
| `stage` | Stufenwechsel mit Begründung | Übergangs-ID | `TransitionView` bekommt die ID |
| `external` | beim Start eingefügte externe Rückmeldung | ID der Notiz | neu, gespeichert mit der Retro |

Die Rückfragen sind die wichtigste Quelle, weil sie genau zeigen, wo die freigegebene Spec nicht ausgereicht hat. Der Prompt weist darauf hin.

Gate-1-Kommentare sind enthalten, weil Freigabe-Kommentare oft genau die Lücken benennen (**meine Wahl**). Acceptance (Gate 2), Release und Workflow-Gate-Ereignisse bleiben in dieser Welle außen vor (**meine Wahl**: sie haben heute keine lesende Schnittstelle und tragen selten Spec-Lücken; verlangte Änderungen kommen bereits über `changes_requested`).

### 5.3 Externe Rückmeldungen

- Beim Start können bis zu 5 Notizen mitgegeben werden, je höchstens 4.000 Zeichen, jeweils mit optionaler Quellenangabe (Freitext, etwa ein Link oder „Support-Ticket 4711“) (**meine Wahl**).
- Die Notizen werden mit der Retro gespeichert und sind danach unveränderlich.
- Notizen sind Daten, keine Anweisungen. Der Prompt trennt sie klar ab, damit eingefügter Text die KI nicht umsteuert.

### 5.4 KI-Aufruf

- Zweck `LlmPurpose.RETRO` (existiert bereits, ungenutzt). Prompt `prompts/retro.md`.
- Strukturierte Antwort nach dem bestehenden Muster (`llm.structured`, Prüfung, ein Wiederholungsversuch mit Korrekturhinweis, danach `AiUnavailableException`).
- Akzeptiertes Wissen des Projekts geht als Kontext mit (`KnowledgeContext`), damit die KI nichts vorschlägt, was schon bekannt ist.
- Modellwahl wie bei `/ask`: optionaler `modelRef`, geprüft gegen den Modellkatalog; ohne Angabe das Standardmodell (**meine Wahl**: es gibt keine Modellwahl pro Phase; Ask ist das vorhandene Vorbild).
- Synchroner Aufruf mit Zeitlimit 120 Sekunden wie bei der Spec-Erzeugung (**meine Wahl**). Die Oberfläche zeigt währenddessen einen Ladezustand.
- Ist die Spur zu lang, wird sie gekürzt. Rückfragen, verlangte Änderungen, Review-Kommentare und externe Notizen werden zuletzt gekürzt (**meine Wahl**).

### 5.5 Befunde und Vorschläge

- Die KI liefert höchstens 5 Befunde (**meine Wahl**: wenige, belegte Befunde statt einer langen Liste).
- Ein Befund hat: eine kurze Beschreibung der Lücke, die Verweise (mindestens einer), und optional einen Vorschlag mit Art (`GLOSSARY`, `DECISION`, `STANDARD` oder `RETRO`), Titel und Text.
- **Prüfung auf dem Server:** Jeder Verweis muss in der an die KI gegebenen Spur vorkommen. Ungültige Verweise werden entfernt; ein Befund ohne gültigen Verweis wird verworfen. Titel höchstens 200, Text höchstens 10.000 Zeichen wie bei den Werkstatt-Vorschlägen.
- Vorschläge gehen als `PROPOSED` in die Wissensbasis. Die Herkunft verweist auf Arbeitspunkt und Retro: neue Spalte `knowledge_source.origin_retro_id` (übergeordnete Spec §6.2: Herkunft kann eine Retro sein).
- **Kein doppelter Vorschlag.** Gibt es schon einen offenen Vorschlag mit gleichem Titel zum selben Arbeitspunkt (aus der Werkstatt oder einem früheren Lauf), wird kein neuer angelegt. Der Befund verweist dann auf diesen bestehenden Eintrag und zeigt „bereits vorgeschlagen“ (**meine Wahl**). Dessen Herkunft bleibt unverändert.
- **Übergabe synchron.** Weil der Befund die ID des neuen oder bestehenden Eintrags braucht, ruft `retro` eine neue öffentliche Methode im Wurzelpaket von `knowledge` auf, die diese ID zurückgibt (**meine Wahl**, statt eines Ereignisses ohne Rückgabe). Das ist die erste öffentliche Schnittstelle von `knowledge` neben `shared.KnowledgeContext`. Sie liefert auch den Stand eines Eintrags (offen, angenommen, fehlt) für die Anzeige.

### 5.6 Speicherung

Migration `V21__sdlc_welle6_retro.sql`:

- `retro`: ID, Arbeitspunkt, Projekt, gestartet von (Persona), Zeitpunkt, verwendetes Modell.
- `retro_note`: externe Notizen (Retro, Reihenfolge, Text, Quellenangabe).
- `retro_finding`: Retro, Reihenfolge, Beschreibung, Verweise (jsonb), Vorschlagsart, -titel, -text, ID des erzeugten Wissenseintrags (falls vorhanden).
- `knowledge_source.origin_retro_id` (nullable).

Abgelehnte Vorschläge werden in der Wissensbasis heute gelöscht. Die Retro zeigt dann „abgelehnt oder entfernt“, wenn der verknüpfte Eintrag fehlt (**meine Wahl**: kein Umbau der Ablehnung in dieser Welle).

### 5.7 Audit

Nach jeder Retro ein Audit-Ereignis `RETRO_COMPLETED` mit Ziel `WORK_ITEM` und Anzahl der Befunde und Vorschläge. Damit erscheint die Retro im Compliance-Trace. Der KI-Aufruf selbst steht wie alle Aufrufe in `llm_call`.

### 5.8 Oberfläche

- Neuer Reiter **„Retro“** am Arbeitspunkt, zwischen „Release“ und „Compliance & Trace“.
- Oben: Knopf „Retro starten“, ein aufklappbarer Bereich „Externe Rückmeldung hinzufügen“ (Text und Quelle) und, falls vorhanden, die Modellwahl wie bei `/ask`. Ist keine freigegebene Version vorhanden, ist der Knopf deaktiviert, mit Hinweis.
- Darunter die Läufe, neuester zuerst. Je Befund: Beschreibung, Verweise als lesbare Marken (zum Beispiel „Rückfrage vom 20.10. von Tom“), Vorschlag mit Art und Titel und dessen Stand: offen, angenommen oder abgelehnt/entfernt. Ein Link führt zur Vorschlagsliste der Wissensbasis.
- In der Vorschlagsliste der Wissensbasis zeigt ein Vorschlag aus einer Retro seine Herkunft („Retro zu PROJ-347“).
- Texte auf Deutsch, Umlaute korrekt, Tastatur- und Screenreader-tauglich (axe-Prüfung wie bei den anderen Reitern).

### 5.9 Schnittstelle

- `POST /api/work-items/{key}/retros` mit `{ notes: [{ text, source }], modelRef? }` → die gespeicherte Retro mit Befunden.
- `GET /api/work-items/{key}/retros` → alle Läufe mit Befunden und dem Stand der Vorschläge.
- CSRF wie bei allen ändernden Anfragen. Keine Persona-Angabe im Body.

## 6. Constraints

- Spring Modulith: `retro` liest über die öffentlichen Wurzelpakete von `feature`, `workshop`, `spec`, `review`, `approval`, `knowledge`, `project`, `persona`, `ai`. Die Erweiterungen in Abschnitt 5.2 und 5.5 sind kleine Ergänzungen dieser Wurzelpakete; nur die Vorschlagsmethode in `knowledge` schreibt.
- Tests ohne echte KI: `ScriptedLlmGateway` bekommt einen Zweig für `RETRO` mit vorbereiteten Antworten (`*-retro.json`), darunter eine Antwort mit einem erfundenen Verweis, um die Prüfung zu testen.
- Keine neuen Abhängigkeiten.
- Nächste freie Migration: `V21`.

## 7. Was dem Builder überlassen bleibt

- Form des Prompts und die genaue Darstellung der Spur darin.
- Wie die Änderung zwischen Spec-Versionen dargestellt wird (einfacher Textvergleich genügt).
- Genaue Kürzungsgrenzen der Spur.
- Darstellung der Verweis-Marken im Detail.

## 8. Abnahme

1. Eine Person mit Rolle PO, BA, RE, DEV oder QA im Projekt startet eine Retro für einen Arbeitspunkt mit freigegebener Version und erhält Befunde. VIEWER und Nicht-Mitglieder werden abgelehnt (403 bzw. 404).
2. Ohne freigegebene Version wird die Retro mit 409 und verständlicher Meldung abgelehnt.
3. Jeder gespeicherte Befund hat mindestens einen Verweis, der auf ein Ereignis der Spur dieses Arbeitspunkts zeigt. Ein von der KI erfundener Verweis wird entfernt; ein Befund nur mit erfundenen Verweisen erscheint nicht.
4. Eine Rückfrage zur Spec und eine externe Notiz erscheinen in der Spur und können als Verweis dienen.
5. Vorschläge erscheinen als `PROPOSED` in der Wissensbasis mit Herkunft Retro und Arbeitspunkt. Vor der Annahme sind sie nicht im KI-Kontext; nach der Annahme schon.
6. Ein zweiter Lauf mit gleichem Vorschlag legt keinen doppelten offenen Vorschlag an; sein Befund zeigt „bereits vorgeschlagen“ und verweist auf den bestehenden Eintrag.
7. Eine Version, zu der Änderungen verlangt wurden (`SUPERSEDED`), reicht allein nicht für eine Retro.
8. Die Retro ändert keine Spec-Version, kein Ticket und kein akzeptiertes Wissen.
9. `RETRO_COMPLETED` steht im Audit-Trail des Arbeitspunkts.
10. Der Reiter „Retro“ zeigt Läufe, Befunde, Verweise und den Stand der Vorschläge; axe-Prüfung ohne Verstöße.
