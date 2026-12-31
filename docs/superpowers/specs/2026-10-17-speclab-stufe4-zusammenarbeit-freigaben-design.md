# SpecLab Stufe 4 — Zusammenarbeit & Freigaben

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 2
**Baut auf:** [Integrationen & Benachrichtigungen](./2026-10-17-speclab-stufe4-integrationen-design.md), [SSO, Projekte & Rollen](./2026-10-17-speclab-stufe4-sso-projekte-rollen-design.md)

---

## 1. Problem

SpecLab ist heute ein Werkzeug für den RE, an das andere Rollen nur für die Freigabe herankommen. Damit eine Spec wirklich *gemeinsam* entsteht und Freigaben nicht zum Flaschenhals werden, fehlt:

- **Mitreden ohne Aufwand:** Kommentare gibt es im Review (`review_comment`), aber keine @Mentions, keine Antworten im Thread und keine Benachrichtigung.
- **Freigeben ohne Toolwechsel:** Wer freigeben soll (PO, Fachbereich, Security), muss SpecLab öffnen, sich anmelden und die Stelle finden. Genau dort bleiben Freigaben liegen; der `WorkflowTimeoutJob` eskaliert dann nur noch.
- **Abwesenheit:** Es gibt keine Vertretung. Ist der einzige PO im Urlaub, steht das Gate.
- **Vier-Augen-Prinzip:** Dieselbe Person kann heute fachlich mehrere Rollen bedienen; für regulierte Bereiche muss das ausgeschlossen werden können.
- **Fachbereich versteht die Spec nicht:** Szenarien in Given/When/Then und technische Designabschnitte sind für Fachbereich und Management schwer zu lesen.
- **Kein Ergebnis für den Fachbereich nach dem Release:** Release-Notes in verständlicher Sprache fehlen (im SDD-Konzept als Ausblick genannt).

## 2. Ziele

1. Kommentare mit **@Mentions, Threads und Reaktionen** an jeder Stelle einer Spec.
2. **Freigabe aus Teams und Mail** heraus, sicher und ohne erneutes Anmelden für einfache Fälle.
3. **Vertretungen** und **Delegation** von Freigaben mit Zeitraum.
4. **Vier-Augen-Regeln** pro Workflow-Vorlage.
5. Eine **Fachbereichs-Ansicht** jeder Spec in Klartext.
6. **Release-Notes** für Fachbereich und Kunden per Klick.
7. **Präsenz und Bearbeitungshinweise**, damit zwei Personen nicht gleichzeitig dasselbe ändern.

## 3. Nicht-Ziele

- Echtzeit-Co-Editing auf Zeichenebene (CRDT). Präsenz + Abschnittssperre reicht für Specs.
- Ein Ersatz für Teams/Slack-Diskussionen.

## 4. Konzept

### 4.1 Kommentare und Mentions

- `review_comment` wird zu einem allgemeinen `comment`: Anker (Anforderung, Szenario, Task, Entscheidung, Design-Abschnitt, ganze Spec), `parent_id` für Threads, `mentions`, `reactions`, `resolved_by`.
- `@Name` schlägt Mitglieder des Projekts vor; `@RE`, `@QA` usw. erwähnen die Rolle im Projekt.
- Erwähnungen erzeugen eine Benachrichtigung (Spec 4) und einen Inbox-Eintrag.
- Auch `VIEWER` (Spec 1) dürfen kommentieren. So kommt der Fachbereich ohne Freigaberecht ins Gespräch.

### 4.2 Freigabe aus Teams und Mail

- Die Benachrichtigung „Freigabe angefordert“ enthält: Kurzfassung in Klartext (4.5), Änderungen gegenüber der letzten freigegebenen Version, offene Kommentare, Frist.
- **Teams (Adaptive Card):** Buttons „Freigeben“, „Ablehnen (mit Begründung)“, „Enthalten“, „In SpecLab öffnen“. Die Aktion läuft über den Teams-Bot; die Identität kommt aus Entra ID (gleicher Benutzer wie im SSO).
- **Mail:** Links auf eine Freigabeseite mit **signiertem, einmal verwendbarem Token** (gebunden an Person, Workflow-Instanz, Spec-Version und Frist, z. B. 72 Stunden).
  - Für Projekte mit Datenklasse bis `INTERNAL` reicht der Token.
  - Ab `CONFIDENTIAL` verlangt die Seite zusätzlich eine SSO-Anmeldung (Schritt-für-Schritt, ohne die Spec erneut suchen zu müssen).
- Die Entscheidung geht in den bestehenden Pfad `ApprovalService.recordApproval` und das Audit (`workflow_events`) mit Kanal `TEAMS` bzw. `MAIL`.
- **Wichtig:** Ist die Spec seit Versand geändert worden, ist der Link ungültig und die Seite zeigt die neue Version. Niemand gibt versehentlich einen alten Stand frei.

### 4.3 Vertretung und Delegation

- Person hinterlegt Abwesenheit mit Zeitraum und Vertretung (pro Projekt oder allgemein). Optional Abgleich mit dem Outlook-Abwesenheitsstatus über Graph.
- Während der Abwesenheit gehen Freigabe-Anfragen an die Vertretung; im Audit steht „freigegeben von Sara in Vertretung für Paul“.
- Die Vertretung braucht dieselbe Projektrolle. Fehlt sie, warnt SpecLab beim Anlegen der Vertretung.
- Ad-hoc-Delegation einer einzelnen Freigabe mit Begründung, wenn die Vorlage das erlaubt.

### 4.4 Vier-Augen-Regeln

- Neue Optionen in der Workflow-Vorlage (JSON) pro Stage:
  - `distinctApprovers: true` — dieselbe Person kann nicht zwei Freigaben derselben Stage abgeben, auch nicht mit zwei Rollen.
  - `authorCannotApprove: true` — wer die Spec zuletzt inhaltlich geändert hat, kann nicht freigeben.
  - `requiresRoles: ["PO", "SECURITY"]` — bestehende Rollenliste, erweitert um projektspezifische Zusatzrollen.
- Verstöße liefern `409` mit Klartext und werden im UI vor dem Klick erklärt („Du hast diese Version bearbeitet und kannst sie daher nicht freigeben“).

### 4.5 Fachbereichs-Ansicht

- Umschalter „Technisch | Fachlich“ an jeder Spec.
- Die fachliche Ansicht zeigt: Ziel und Nutzen in zwei Sätzen, „Was sich für Nutzer ändert“, Beispiele aus den Szenarien als kurze Geschichten, offene Punkte, Entscheidungen mit Begründung. Technisches Design und Tasks sind ausgeblendet.
- Text erzeugt die KI aus der freigegebenen Spec (Zweck `BUSINESS_SUMMARY`, Spec 2), gekennzeichnet als KI-Zusammenfassung und vom RE bestätigbar. Die bestätigte Fassung wird mit der Spec-Version gespeichert und ändert sich nicht still.

### 4.6 Release-Notes

- Aus den Specs eines Releases (bestehende `release`- und `changelog`-Daten) erzeugt SpecLab Release-Notes in drei Varianten: **Fachbereich**, **Kunden/Endnutzer** und **technisch**.
- Vorschau, Bearbeitung und Freigabe durch PO; danach Veröffentlichung nach Confluence und Teams (Spec 4) bzw. als Markdown/PDF.
- Jeder Eintrag verlinkt Ticket und Spec. Damit entsteht nebenbei der Trace aus Spec 6.

### 4.7 Präsenz und Bearbeitung

- Avatare der Personen, die gerade dieselbe Spec offen haben. Dafür braucht es einen **neuen, dauerhaften Live-Kanal** (SSE-Endpunkt pro Projekt, z. B. `GET /api/projects/{key}/events`); heute nutzt SpecLab SSE nur pro Anfrage für KI-Antworten (`SseSupport`). Derselbe Kanal aktualisiert Board und Inbox ohne Neuladen; die Verteilung auf mehrere Instanzen beschreibt [Betrieb & Skalierung](./2026-10-17-speclab-stufe4-betrieb-skalierung-design.md).
- Wer einen Abschnitt bearbeitet, sperrt ihn weich: Andere sehen „Lena bearbeitet gerade dieses Szenario“ und können trotzdem kommentieren.
- Speichern mit Optimistic Locking (bestehende `version`-Spalten); bei Konflikt zeigt SpecLab beide Fassungen.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Freigabe aus Teams
  Angenommen Paul ist PO in PROJ und hat Teams als Kanal
  Wenn PROJ-347 auf seine Freigabe wartet und er in der Adaptive Card "Freigeben" wählt
  Dann ist die Freigabe im Workflow gespeichert, Kanal TEAMS
  Und die Karte zeigt "Freigegeben von dir, 14:02"

Szenario: Veralteter Freigabelink
  Angenommen Paul hat einen Freigabelink für Spec-Version 2 erhalten
  Und inzwischen ist Version 3 entstanden
  Wenn Paul den Link öffnet
  Dann sieht er Version 3 mit den Änderungen und der Link aus der Mail ist ungültig

Szenario: Vertretung
  Angenommen Paul ist bis Freitag abwesend und Sara ist als Vertretung eingetragen und PO in PROJ
  Wenn eine Freigabe für Paul angefordert wird
  Dann erhält Sara die Anfrage
  Und das Audit zeigt "Sara in Vertretung für Paul"

Szenario: Autor darf nicht freigeben
  Angenommen die Stage hat authorCannotApprove
  Und Tom hat die aktuelle Spec-Version bearbeitet
  Wenn Tom freigeben will
  Dann antwortet SpecLab mit 409 und einer Erklärung

Szenario: Mention benachrichtigt
  Wenn Lena an Szenario 3 "@sara bitte prüfen" kommentiert
  Dann erhält Sara eine Benachrichtigung mit Link auf genau dieses Szenario
```

## 6. Risiken

- **Freigabe per Link** ist ein Sicherheitsthema. Token kurzlebig, einmalig, gebunden an Version und Person; ab `CONFIDENTIAL` immer SSO. Bewertung mit der IT-Security des Pilotkunden einplanen.
- **Teams-Bot** braucht eine registrierte Azure-App und Admin-Consent. Mail als Rückfall muss allein tragfähig sein.
- **KI-Zusammenfassung** kann vereinfachen, wo es nicht darf. Darum Bestätigung durch den RE und klare Kennzeichnung.

## 7. Offene Fragen

- Reicht der signierte Mail-Link für `INTERNAL`, oder will der Pilotkunde grundsätzlich SSO bei jeder Freigabe?
- Sollen Release-Notes eine eigene Freigabe-Stage in der Workflow-Vorlage bekommen?
