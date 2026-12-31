# SDLC-Workflow Welle 5 – Ticket-Ableitung und Spec-Übergabe (Welle-Design)

**Datum:** 2026-10-20 · **Status:** umgesetzt (Plan: docs/superpowers/plans/2026-10-20-speclab-sdlc-welle5-uebergabe.md)
**Übergeordnet:** [KI-gestützte Spezifikationsarbeit](2026-10-18-speclab-ki-sdlc-workflow-design.md), Abschnitt 8, Punkt 5
**Baut auf:** Welle 4 (`3ad252c`), Quellen und Annahmen je Anforderung

Entscheidungen, die ich selbst getroffen habe, sind mit **(meine Wahl)** markiert. Alles andere stammt aus der übergeordneten Spec.

## 1. Intention

Eine freigegebene Spec soll ohne Umwege dorthin, wo Entwickler arbeiten: als Tickets in Jira und als Paket oder lesende Schnittstelle für ihr lokales Werkzeug. Gleichzeitig muss die Grenze halten: SpecLab schreibt weder Code noch ins Ziel-Repository.

## 2. Ziele

1. `/to-tickets`: aus einer freigegebenen Spec entsteht eine Vorschau mit Anforderungen, Szenarien und „blockiert durch“-Beziehungen. Erst nach Bestätigung entstehen Tickets.
2. Wiederholung nach einem Teilfehler legt bereits angelegte Tickets nicht erneut an.
3. Spec-Übergabe: herunterladbares Markdown-Paket **und** lesender MCP-Zugriff liefern dieselbe ausgewählte Spec-Version mit Szenarien, Entscheidungen, Glossar, Standards, Versions-IDs und Quellenreferenzen.
4. Rückfragen zur Spec: der Entwickler erfasst eine Lücke, die er bei der Umsetzung findet. Eine geänderte Anforderung bleibt Sache einer neuen Spec-Version mit neuer Freigabe.
5. Die Repository-Schreibpfade werden entfernt: `SpecService.submit` ruft heute `openMergeRequest` auf, `ReviewOutcomeListener` ruft `merge` auf.

## 3. Nicht-Ziele

- Kein Code, kein Patch, keine Ausführung lokaler Werkzeuge (Spec §5, §6.3).
- Kein schreibender MCP-Zugriff. Der MCP-Server ist ausschließlich lesend.
- Keine Versionsansicht und keine Merge-Erkennung (Welle 2, bereits umgesetzt).
- Keine Freigabe aus Teams/Mail (Welle 6 der Stufe-4-Planung).

## 4. Entscheidungen

### 4.1 Ticket-Ableitung

- **Vorschau vor Anlage.** Die Vorschau zeigt je Anforderung den Titel, die Szenarien und die Abhängigkeiten. Nichts geht nach Jira ohne Bestätigung der Person.
- **Anlage nur lokal.** Tickets entstehen in SpecLab (`LocalTicketAdapter`, Tabellen `local_*`). SpecLab legt keine Issues in Jira an und setzt dort keine Verknüpfungen. `JiraTicketSystem.create` bleibt unangetastet, kein neuer Schreibpfad, keine neuen Zugangsdaten (**Entscheidung des Users: Option A**).
- **Idempotenz.** Jede Anforderung bekommt eine stabile Zuordnung zu ihrem Ticket in einer eigenen Tabelle (**meine Wahl**). Ein zweiter Lauf legt nur fehlende Tickets an. Bei einem Abbruch zwischen Anlage und Speichern wird vor dem Neuanlegen nach der Zuordnungs-Markierung gesucht (**meine Wahl**).
- **Stabile Anforderungs-Identität.** Jede Anforderung erhält in `V20__sdlc_welle5.sql` einen Schlüssel `requirement_key`, der über Versionen hinweg gleich bleibt. Er wird beim Kopieren einer Version (`copyAsNext`) übernommen und bei neuen Anforderungen neu vergeben (**Entscheidung des Users: Option A**).
  - Unveränderte Anforderung: behält ihr Ticket.
  - Geänderte Anforderung (Titel, Text, Szenarien): das bestehende Ticket wird in SpecLab aktualisiert, mit Hinweis auf die neue Version.
  - Entfernte Anforderung: das Ticket wird in SpecLab geschlossen, nicht gelöscht.
- **Abhängigkeiten.** Jede Anforderung kann in der Entwurfsversion auf andere Anforderungen verweisen (`requirement.depends_on`, nur in DRAFT bearbeitbar, **meine Wahl**). Zyklen werden in der Vorschau abgelehnt.
- **„Blockiert durch“.** Wird nur in SpecLab gespeichert und in der Vorschau sowie an den Tickets angezeigt. Es gibt keine Verknüpfung in Jira (Folge aus Option A).

### 4.2 Spec-Übergabe

- **Markdown-Paket.** Eine Datei je freigegebener Spec-Version: Anforderungen mit Quellen, Szenarien, Annahmen, Entscheidungen, Glossar und relevante Standards. Versions-ID im Kopf. Keine generierten Implementierungsdateien.
- **Lesender MCP-Server.** Stellt dieselben Inhalte als Ressourcen und Such-Werkzeug bereit. Transport: Streamable HTTP im bestehenden Backend unter `/mcp` (**meine Wahl**: kein zweiter Prozess, bestehende API-Token-Authentifizierung).
- **Rechte.** Zugriff nur mit einem API-Token, das den Scope `spec:export` hat (bestehender Scope aus `ApiTokenService`, **meine Wahl**: kein neuer Scope). Ein Token ist genau einem Projekt zugeordnet; ohne Projekt wird es für Spec-Export abgelehnt (**meine Wahl**). Export ist nur für Rollen Dev und QA erlaubt (Spec §6.5), geprüft gegen die Rolle der Person, die das Token angelegt hat, bei jedem Zugriff. Verliert sie die Rolle, verliert das Token den Zugriff.
- **Freigegebene Versionen sind unveränderlich.** Der Export liest nur; Entwürfe und Versionen in Prüfung werden nicht exportiert (**meine Wahl**). `APPROVED` und `SUPERSEDED` bleiben lesbar und exportierbar, damit Tickets und Entwickler-Arbeit ihre Version wiederfinden; das Paket kennzeichnet `SUPERSEDED` deutlich (**meine Wahl**). Rückfragen können nur an der jeweils aktuellen Version angelegt werden (**meine Wahl**).

### 4.3 Rückfragen zur Spec

- Neue Entität `spec_question` mit Spec-Version, Text, Person, Status `OPEN` oder `ANSWERED` und optionaler Antwort.
- Rückfragen ändern keine freigegebene Version. Eine Änderung läuft über die bestehende neue Version und Freigabe.
- Anlage über die Werkstatt-Oberfläche und API für Dev; PO und BA können beantworten.

### 4.4 Repository-Schreibpfade entfernen

- `CodeRepository` verliert `openMergeRequest` und `merge`. Lesende Methoden bleiben.
- `SpecService.submit` ruft das Repository nicht mehr auf; der Merge-Request-Verweis entfällt. Die Spec wird exportiert, nicht eingereicht.
- `ReviewOutcomeListener` ruft nichts mehr im Repository auf.
- Die Durchsetzung erfolgt über den Port: ohne Schreibmethoden kann kein Schreibpfad mehr aufgerufen werden. Zusätzlich wird die Repository-Anbindung nur mit Leserechten konfiguriert (Betriebsdokumentation).

## 5. Constraints

- Spring Modulith: `spec`, `integration` und `knowledge` sprechen nur über öffentliche Schnittstellen und Events. Der MCP-Server liegt im Modul `spec` oder einem eigenen Paket `mcp` unter `spec`, nicht in `shared`.
- Persona kommt immer aus der Sitzung oder dem API-Token, nie aus Request-Daten.
- Migration `V20__sdlc_welle5.sql` (nächste freie Nummer).

## 6. Was dem Builder überlassen bleibt

- Konkrete Form des Markdown-Pakets (Abschnittsreihenfolge, Überschriften), solange Versions-ID und Quellen enthalten sind.
- Protokoll-Details des Such-Werkzeugs im MCP-Server.
- Oberfläche für die Vorschau und die Rückfrage-Liste.

## 7. Abnahme

1. `/to-tickets` zeigt eine Vorschau; ohne Bestätigung entsteht kein Ticket.
2. Ein zweiter Lauf nach Teilfehler legt keine Tickets doppelt an.
3. Das Paket und der MCP-Zugriff liefern dieselbe Spec-Version mit denselben Quellen.
4. Ein Token ohne `spec:export`, ohne Projekt oder aus einem anderen Projekt erhält keine Inhalte.
5. Der Code enthält keine Schreibmethode mehr gegen das Repository; `SpecService.submit` und `ReviewOutcomeListener` rufen es nicht auf.
6. Eine Rückfrage ändert keine freigegebene Version.
7. Eine neue Spec-Version mit unveränderter Anforderung behält deren Ticket; eine entfernte Anforderung schließt ihr Ticket in SpecLab, ohne es zu löschen.
8. Es entsteht kein Schreibzugriff auf Jira; „blockiert durch“ erscheint nur in SpecLab.
