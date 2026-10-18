# SpecLab Stufe 4 — Agent-Handoff: OpenSpec-Repo & MCP

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 1 (Merge Request, MCP lesend), Welle 2 (MCP schreibend, Rückmeldung)

---

## 1. Problem

Der Wert von SpecLab entsteht vor der Umsetzung und endet dort. Die Spec kommt beim Entwickler und beim Coding-Agent (Claude Code, Antigravity, Copilot) heute nicht an:

- `OpenSpecRenderer` erzeugt bereits `openspec/changes/<change>/proposal.md`, `design.md`, `tasks.md` und `specs/<capability>/spec.md`. Die Dateien werden aber nur angezeigt (`GET /api/specs/{vid}/files`) und landen über den Demo-Adapter `DemoRepoAdapter` nirgends.
- Ein Coding-Agent kann SpecLab nicht fragen („Welche Szenarien gehören zu PROJ-347?“, „Ist Task 3 freigegeben?“).
- Was in der Umsetzung passiert (Tasks erledigt, MR gemergt, Rückfragen), fließt nicht zurück. Der RE sieht den Stand erst wieder im Jira-Status.

Für Entwickler ist das der Unterschied zwischen „noch ein Tool für die Fachseite“ und „die beste Vorlage, die mein Agent je bekommen hat“.

## 2. Ziele

1. **Spec als Merge Request:** Nach Freigabe (Gate 1) erzeugt SpecLab einen Branch und einen Merge Request mit den OpenSpec-Dateien im Ziel-Repository des Projekts.
2. **MCP-Server:** SpecLab stellt Specs, Szenarien, Tasks, Entscheidungen und das Projekt-Glossar als MCP-Ressourcen und -Tools bereit.
3. **Rückkanal:** Task-Status, verknüpfte MRs und Rückfragen des Agents kommen in SpecLab an und sind am Work Item sichtbar.
4. **Spec-Drift erkennen:** Ändert sich die Spec nach dem Handoff, sieht der Entwickler das im MR, und der RE sieht, dass die Umsetzung auf einer alten Version basiert.

## 3. Nicht-Ziele

- SpecLab startet oder steuert keine Coding-Agents.
- SpecLab merged nichts und ändert keinen Anwendungscode.
- Kein eigenes Git-Hosting.

## 4. Konzept

### 4.1 Repo-Anbindung

- Echte Adapter für die bestehende `CodeRepository`-Naht: **GitLab** (REST v4) und **GitHub** (REST/GraphQL). Auswahl pro Projekt (Spec 1), Zugangsdaten über Projekt-Integrationseinstellungen (Token-Verweis, nie im Klartext in der DB).
- Konfiguration pro Projekt: Repository, Zielbranch (z. B. `develop`), Pfad-Präfix (Standard `openspec/`), Branch-Schema (`spec/{ticket}-{slug}`), Labels.
- Demo-Profil: `DemoRepoAdapter` bleibt, zeigt den MR aber als lokal erzeugtes Artefakt mit sichtbarem Hinweis „Demo“.

### 4.2 Handoff-Ablauf

1. Gate 1 ist erfüllt (Workflow-Engine). Ein Listener auf das bestehende Ereignis `SpecApproved` startet den Handoff.
2. SpecLab rendert die Dateien (`OpenSpecRenderer`), ergänzt eine Kopfzeile mit Spec-Version, Freigebenden und Link, und legt Branch + MR an.
3. Der MR-Text enthält: Zusammenfassung in Klartext, Liste der Szenarien, Tasks als Checkliste, Link zurück zu SpecLab, Hinweis auf KI-Anteile (Spec 2, Herkunft).
4. Das Work Item zeigt „An Entwicklung übergeben — MR !123“. Der Workflow kann so konfiguriert werden, dass die Stage `IMPLEMENTATION` erst nach erfolgreichem Handoff erreicht wird.
5. **Erneute Freigabe einer neuen Spec-Version** aktualisiert den bestehenden MR (neuer Commit) statt einen zweiten zu öffnen; der MR bekommt einen Kommentar mit dem Diff der Spec in Klartext.

Optional pro Projekt: Handoff schon bei Status „Entwurf freigegeben zur Durchsicht“ als Draft-MR, damit Entwickler früh mitlesen.

### 4.3 MCP-Server

- Eigener Endpunkt `/mcp` (Streamable HTTP), Authentifizierung über API-Token (Spec 1) oder OAuth gemäß MCP-Autorisierung. Ein Token sieht nur die Projekte seines Besitzers.
- **Ressourcen** (lesend, Welle 1):
  - `speclab://projects/{key}/specs/{ticket}` — aktuelle freigegebene Spec als Markdown (OpenSpec-Format)
  - `speclab://projects/{key}/specs/{ticket}/scenarios` — Given/When/Then als Gherkin
  - `speclab://projects/{key}/glossary` — Projekt-Glossar
  - `speclab://projects/{key}/decisions/{ticket}` — Entscheidungen aus dem Workshop mit Begründung
- **Tools** (lesend, Welle 1): `search_specs(query)`, `get_spec(ticket, version?)`, `list_open_tasks(ticket)`.
- **Tools** (schreibend, Welle 2): `update_task_status(ticket, task, status, evidence?)`, `ask_requirements_engineer(ticket, question)`. Schreibende Tools ändern nie den Inhalt einer freigegebenen Spec.
- **Prompt** (Welle 2): `implement_spec(ticket)` — ein vorbereiteter Einstieg für Agents, der Spec, Szenarien, Glossar und Konventionen des Repos (`AGENTS.md`) zusammenführt.
- Jeder MCP-Zugriff wird im Audit protokolliert (wer, welches Token, welche Ressource).

### 4.4 Rückfragen vom Agent an den RE

- `ask_requirements_engineer` legt eine Frage am Work Item an (gleiche Struktur wie Workshop-Fragen) und benachrichtigt die RE-Rolle des Projekts (Spec 4/5).
- Die Antwort ist für den Agent über `get_spec` bzw. eine Ressource `.../questions` abrufbar.
- Ändert die Antwort die Anforderung, entsteht eine neue Spec-Version mit Gate-Pflicht. Eine Antwort allein ändert nichts Freigegebenes.

### 4.5 Rückkanal aus dem Repo

- Webhooks (GitLab/GitHub) für MR-Status und Commits; Fallback: Polling wie bei Jira (Phase D), damit es auch ohne öffentliche URL funktioniert.
- Erkannte Ereignisse: MR geöffnet, Review angefordert, gemergt; Commits mit Ticket-Key; Häkchen in `tasks.md` im Branch.
- Anzeige im Work Item als Zeitstrahl-Einträge (bestehender `TimelineController`) und als Fortschritt „Tasks 4/9“ auf der Board-Karte.
- **Spec-Drift:** Basiert ein MR auf Spec-Version 2, die aktuelle freigegebene Version ist 3, zeigen MR-Kommentar und Work Item eine Warnung.

## 5. Datenmodell

| Tabelle | Felder (Kern) |
|---|---|
| `repo_link` | `work_item_id`, `provider`, `repo`, `branch`, `mr_iid`, `mr_url`, `spec_version_id`, `state` |
| `task_progress` | `spec_task_id`, `status` (`OPEN`, `IN_PROGRESS`, `DONE`), `source` (`MCP`, `REPO`, `MANUAL`), `evidence_url`, `updated_at` |
| `agent_question` | `work_item_id`, `question`, `asked_via` (`MCP`), `token_id`, `answer`, `answered_by`, `answered_at` |

## 6. Akzeptanzkriterien

```gherkin
Szenario: Handoff nach Freigabe
  Angenommen Projekt PROJ ist mit einem GitLab-Repo verbunden
  Und die Spec von PROJ-347 erfüllt Gate 1
  Dann existiert ein Branch spec/PROJ-347-payment-retry mit openspec/changes/payment-retry/*
  Und ein Merge Request mit Link zurück zu SpecLab
  Und das Work Item zeigt den Merge Request

Szenario: Agent liest die Spec über MCP
  Angenommen ein Entwickler hat ein API-Token für Projekt PROJ
  Wenn sein Coding-Agent get_spec("PROJ-347") aufruft
  Dann erhält er die freigegebene Spec mit Szenarien und Entscheidungen
  Und der Zugriff steht im Audit

Szenario: Kein Zugriff auf fremde Projekte
  Angenommen das Token gehört Tom, der kein Mitglied von SECRET ist
  Wenn get_spec("SECRET-1") aufgerufen wird
  Dann meldet der MCP-Server "nicht gefunden"

Szenario: Rückfrage des Agents
  Wenn ein Agent ask_requirements_engineer("PROJ-347", "Gilt der Retry auch für SEPA?") aufruft
  Dann sieht die RE-Rolle von PROJ die Frage in der Inbox
  Und nach der Antwort liefert get_spec die Antwort als offene Klärung mit Hinweis "nicht freigegeben"

Szenario: Spec-Drift
  Angenommen der MR basiert auf Spec-Version 2
  Wenn Version 3 freigegeben wird
  Dann wird der MR aktualisiert und kommentiert
  Und das Work Item zeigt "Umsetzung basiert auf älterer Spec-Version", bis der neue Stand im Branch ist
```

## 7. Risiken

- **Schreibrechte ins Repo** sind in Unternehmen heikel. Gegenmittel: minimaler Token-Umfang (nur Branches mit Präfix `spec/`, nur MRs), dokumentiert für GitLab-Projektzugriffstokens und GitHub-Apps.
- **Konflikte im `openspec/`-Ordner** bei parallelen Specs auf dieselbe Capability. Delta-Specs je Change vermeiden das weitgehend; Konsolidierung (`/opsx:archive`) bleibt Aufgabe des Teams.
- **MCP ist noch jung;** Clients unterstützen OAuth unterschiedlich. Bearer-Token als Basis, OAuth als Zusatz.

## 8. Offene Fragen

- GitLab oder GitHub zuerst (siehe Übersicht, offene Entscheidung 4)?
- Soll der Archiv-Schritt (`/opsx:archive`: Delta-Specs in die Haupt-Specs übernehmen) nach dem Release automatisch als zweiter MR vorgeschlagen werden?
