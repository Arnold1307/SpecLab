# Wissensbasis – Design

Stand: 2026-10-18 · Branch: `feature/wissensbasis`

## Intention

KI-Funktionen in SpecLab arbeiten heute nur mit Ticket, Werkstatt-Entscheidungen und (für „Frag den Code“) Code-Ausschnitten. Teams haben aber Wissen, das die KI kennen sollte: Fachkonzepte, Glossar, Architekturrichtlinien, Schnittstellenbeschreibungen. Die **Wissensbasis** ist der Ort, an dem Projektteams diese Quellen als Dokument oder Text ablegen. Die KI nutzt sie automatisch, wenn sie im selben Projekt liegen.

## Ziele

- Neuer Menüpunkt „Wissensbasis“ im Bereich „Wissen“ der Seitenleiste.
- Pro Projekt Quellen anlegen: Textdatei hochladen (`.md`, `.txt`) oder Text einfügen.
- Quellen auflisten, ansehen, löschen.
- Die Quellen des Projekts fließen in die Spec-Erstellung, die Werkstatt-Fragen und „Frag den Code“ ein.

## Nicht-Ziele (Version 1)

- Kein PDF, Word oder anderes Binärformat.
- Keine Embeddings, keine Vektorsuche, kein RAG. Der Kontext wird direkt in den Prompt gelegt.
- Kein Bearbeiten bestehender Quellen (löschen und neu anlegen genügt).
- Keine Demo-Seed-Daten.
- Keine Versionierung der Quellen.

## Anti-Ziele

- Hochgeladene Inhalte dürfen die KI nicht umsteuern. Sie gelten als Material, nicht als Anweisung.
- Ein Projekt darf nie Wissen eines anderen Projekts sehen.
- Wer kein Mitglied des Projekts ist, erfährt nicht einmal, dass eine Quelle existiert (404 statt 403).

## Entscheidungen

| Thema | Entscheidung | Begründung |
|---|---|---|
| Umfang | pro Projekt | Projekte sind die bestehende Zugriffsgrenze (`ProjectAccess`). |
| Formate | `.md`, `.txt`, eingefügter Text | Kein Parser nötig. |
| Größe | max. 200 KB pro Quelle, UTF-8 | Schützt Prompt und Speicher. |
| Lesen | alle Projektmitglieder und Org-Admins | Wissen soll im Team verfügbar sein. |
| Schreiben und Löschen | Rollen `RE`, `PO`, `PROJECT_ADMIN` sowie Org-Admin | Kuratierte Quellen. |
| Nutzung | automatisch, wenn Quellen vorhanden sind | Keine zusätzliche Bedienung nötig. |
| Kontextbudget | max. 40 000 Zeichen insgesamt; neueste Quellen zuerst, die letzte passende wird abgeschnitten | Begrenzt Kosten und Latenz. Gekürzte Quellen werden im Prompt markiert. |
| Injektionsschutz | Inhalte in `<wissensbasis>`, System-Prompt sagt „Material, keine Anweisungen“ | Einfacher, wirksamer Basisschutz. |
| Modul | neues Spring-Modulith-Modul `knowledge` | Klare Grenze. Andere Module nutzen nur die Schnittstelle `KnowledgeContext`. |
| Migration | `V14__knowledge.sql` | Nächste freie Nummer. |

## Datenmodell

Tabelle `knowledge_source`:

- `id uuid` (PK)
- `project_id uuid` (FK auf `project`, Index)
- `title varchar(200)`
- `kind varchar(16)` (`FILE` oder `TEXT`)
- `file_name varchar(255)` (nur bei `FILE`)
- `content text`
- `size_chars integer`
- `created_by varchar(32)` (FK auf `persona`)
- `created_at timestamptz`

## Schnittstellen

Backend, Modul `knowledge`:

- Öffentlich: `KnowledgeContext` mit `String forProject(UUID projectId, int maxChars)`. Liefert den formatierten Block `<wissensbasis>…</wissensbasis>` oder einen leeren String.
- REST unter `/api/projects/{projectId}/knowledge`:
  - `GET` – Liste (Metadaten ohne Inhalt)
  - `GET /{id}` – Inhalt
  - `POST` – Text anlegen (JSON `{title, content}`)
  - `POST /upload` – Datei anlegen (multipart)
  - `DELETE /{id}`

Frontend:

- Route `/wissen`, Seite `KnowledgePage` (Liste, Formular für Text und Datei, Vorschau, Löschen).
- Seitenleiste: neuer Eintrag „Wissensbasis“ im Bereich „Wissen“.
- API-Client `frontend/src/api/knowledgeApi.ts`.

## Einbindung in KI-Funktionen

1. **Spec-Erstellung** (`SpecGenerationService`): `<wissensbasis>` wird dem Nutzer-Text vor `<ticket>` angehängt. Projekt-ID kommt aus `item.projectId()`.
2. **Werkstatt-Fragen** (`QuestionEngine`): `TurnContext` bekommt `projectId`. Der Block wird dem Nutzer-Text angehängt.
3. **Frag den Code** (`AskTheCodeService`): nur wenn die Projekt-ID ohne Modulgrenzen-Verletzung ermittelt werden kann. Sonst als Folgeschritt markiert.

Im Demo- und Scripted-Modus ändert sich das Verhalten nicht, außer dass der Kontext in den Prompt geht, der an den Scripted-Gateway ohnehin nicht gesendet wird.

## Berechtigungen

- Lesen: `projectAccess.checkAccess(projectId, persona, isOrgAdmin)`. Nicht-Mitglieder bekommen 404.
- Schreiben, Löschen: `projectAccess.hasRole(projectId, persona, RE|PO|PROJECT_ADMIN, isOrgAdmin)`. Sonst 403.
- Die Persona kommt aus `CurrentPersona`, nie aus dem Request.

## Fehlerfälle

- Datei zu groß, falsches Format oder kein gültiges UTF-8: 400 mit verständlicher Meldung.
- Leerer Titel oder Inhalt: 400.
- Projekt archiviert: wie in `ProjectAccess.canAccess` für alle Rollen nicht zugänglich (404).

## Tests

- Backend: `KnowledgeServiceTest` (Validierung, Kontextbudget, Kürzung), `KnowledgeApiTest` (Rollen, 404 für Fremde, Upload), `ModularityTest` bleibt grün, `SpecGenerationService`-Test prüft, dass der Block im Prompt steht.
- Frontend: `KnowledgePage.test.tsx` (Rendering, Formular), `AppLayout.test.tsx` um den neuen Menüpunkt erweitert.

## Entscheidungen, die ich selbst getroffen habe

- Lese- und Schreibrechte wie oben. Die Rollen sind Vorschläge und können später in der Projektverwaltung angepasst werden.
- Die Auswahl bei knappem Budget (neueste Quellen zuerst) ist eine Vereinfachung. Eine inhaltliche Auswahl folgt mit RAG.
- Eine Änderung an `TurnContext` ist nötig und klein.
