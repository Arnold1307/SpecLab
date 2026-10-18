# SpecLab Stufe 4 — Spec-Handoff: Export & lesendes MCP

**Datum:** 2026-10-17 · Überarbeitet: 2026-10-18
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Maßgebliche Abgrenzung: [Spezifikationsarbeit mit lokaler Umsetzung](./2026-10-18-speclab-ki-sdlc-workflow-design.md)

SpecLab liefert ausschließlich Specs und Kontext. Code entsteht lokal beim Entwickler. Die frühere Planung eines automatischen Spec-Merge-Requests wird durch Export und lesendes MCP ersetzt. Rückmeldungen werden in SpecLab von Personen erfasst oder als Repository-Ereignisse lesend übernommen.

---

## 1. Problem

Der Wert von SpecLab entsteht vor der Umsetzung und endet dort. Die Spec kommt beim Entwickler und beim Coding-Agent (Claude Code, Antigravity, Copilot) heute nicht an:

- `OpenSpecRenderer` erzeugt bereits `openspec/changes/<change>/proposal.md`, `design.md`, `tasks.md` und `specs/<capability>/spec.md`. Die Dateien werden aber nur angezeigt (`GET /api/specs/{vid}/files`) und landen über den Demo-Adapter `DemoRepoAdapter` nirgends.
- Ein Coding-Agent kann SpecLab nicht fragen („Welche Szenarien gehören zu PROJ-347?“, „Ist Task 3 freigegeben?“).
- Was in der Umsetzung passiert (Tasks erledigt, MR gemergt, Rückfragen), fließt nicht zurück. Der RE sieht den Stand erst wieder im Jira-Status.

Für Entwickler ist das der Unterschied zwischen „noch ein Tool für die Fachseite“ und „die beste Vorlage, die mein Agent je bekommen hat“.

## 2. Ziele

1. **Spec als Export:** Nach Freigabe (Gate 1) stellt SpecLab ein versioniertes Markdown-Paket mit den OpenSpec-Dateien zum Download bereit. Der Entwickler übernimmt es bei Bedarf selbst in sein Repository.
2. **MCP-Server:** SpecLab stellt Specs, Szenarien, Tasks, Entscheidungen und das Projekt-Glossar als MCP-Ressourcen und -Tools bereit.
3. **Rückkanal:** Manuelle Rückfragen und lesend erfasste, verknüpfte Merge Requests sind am Work Item sichtbar.
4. **Spec-Drift erkennen:** Ändert sich die Spec nach dem Handoff, sehen Entwickler und RE in SpecLab, dass die externe Umsetzung einer älteren Version zugeordnet ist.

## 3. Nicht-Ziele

- SpecLab startet oder steuert keine Coding-Agents.
- SpecLab merged nichts und ändert keinen Anwendungscode.
- SpecLab generiert keinen Anwendungscode oder Implementierungs-Patches, führt keine Tests aus und startet auch keine Prozesse auf dem Rechner des Entwicklers.
- Keine Repository-Schreibzugriffe, auch nicht für Spec-Dateien, Branches, Merge Requests oder Kommentare. Keine schreibenden MCP-Tools.
- Kein eigenes Git-Hosting.

## 4. Konzept

### 4.1 Repo-Anbindung

- Lesende Anbindung für Code-Kontext und externe Merge-Metadaten, zunächst GitLab gemäß Projekt-Repo-Design. Tokens haben ausschließlich Leseberechtigungen.
- Konfiguration pro Projekt: Repository und Referenz für den Code-Kontext; kein Schreibbranch und kein Branch-Schema für SpecLab.
- Bestehende `CodeRepository`-Schreibaufrufe werden für den Handoff entfernt. Ein Demo-Profil darf den Download simulieren, aber keine Code-Ausführung oder Repository-Mutation als Produktfunktion anbieten.

### 4.2 Handoff-Ablauf

1. Gate 1 ist erfüllt. Die freigegebene Spec-Version wird für Download und lesendes MCP bereitgestellt.
2. SpecLab rendert die Spec-Dateien (`OpenSpecRenderer`) mit Spec-Version, Freigebenden und Rückverweis. Dateien enthalten Anforderungen und Szenarien, keinen Implementierungscode.
3. Der Entwickler lädt das Paket herunter oder liest es mit seinem lokalen Werkzeug über MCP. Er entscheidet selbst, ob und wo er die Spec-Dateien lokal ablegt und committet.
4. Der Entwickler plant und implementiert lokal und verknüpft seinen extern erstellten Merge Request mit der verwendeten Spec-Version. SpecLab zeigt die Zuordnung an.
5. Eine neu freigegebene Spec-Version erzeugt ein neues abrufbares Paket und einen sichtbaren Änderungshinweis in SpecLab. Frühere Pakete bleiben unverändert; ein Repository-Commit oder MR-Kommentar wird nicht ausgelöst.

### 4.3 MCP-Server

- Eigener Endpunkt `/mcp` (Streamable HTTP), Authentifizierung über API-Token (Spec 1) oder OAuth gemäß MCP-Autorisierung. Ein Token sieht nur die Projekte seines Besitzers.
- **Ressourcen** (lesend, Welle 1):
  - `speclab://projects/{key}/specs/{ticket}` — aktuelle freigegebene Spec als Markdown (OpenSpec-Format)
  - `speclab://projects/{key}/specs/{ticket}/scenarios` — Given/When/Then als Gherkin
  - `speclab://projects/{key}/glossary` — Projekt-Glossar
  - `speclab://projects/{key}/decisions/{ticket}` — Entscheidungen aus dem Workshop mit Begründung
- **Tools** (lesend, Welle 1): `search_specs(query)`, `get_spec(ticket, version?)`, `list_open_tasks(ticket)`.
- Keine schreibenden Tools und kein `implement_spec`-Ausführungswerkzeug. MCP liefert nur vorhandene Spec-Artefakte und Kontext; der lokale Client wird ausschließlich vom Entwickler gesteuert.
- Jeder MCP-Zugriff wird im Audit protokolliert (wer, welches Token, welche Ressource).

### 4.4 Rückfragen des Entwicklers an den RE

- Der Entwickler erfasst eine Rückfrage am Work Item (gleiche Struktur wie Workshop-Fragen). Eine automatische Übertragung lokaler Agent-Sitzungen findet nicht statt.
- Die Antwort ist für den Agent über `get_spec` bzw. eine Ressource `.../questions` abrufbar.
- Ändert die Antwort die Anforderung, entsteht eine neue Spec-Version mit Gate-Pflicht. Eine Antwort allein ändert nichts Freigegebenes.

### 4.5 Rückkanal aus dem Repo

- GitLab-Webhooks für MR-Status und Commits; Fallback: Polling wie bei Jira (Phase D), damit es auch ohne öffentliche URL funktioniert.
- Erkannte Ereignisse: extern erstellter MR geöffnet, Review angefordert, gemergt; Zuordnung zur verwendeten Spec-Version. Ereignisse lösen keine Repository-Schreibaktionen aus.
- Anzeige im Work Item als Zeitstrahl-Einträge (bestehender `TimelineController`) und als Fortschritt „Tasks 4/9“ auf der Board-Karte.
- **Spec-Drift:** Basiert ein MR auf Spec-Version 2, die aktuelle freigegebene Version ist 3, zeigt das Work Item eine Warnung. Der Entwickler aktualisiert seine lokale Grundlage selbst.

## 5. Datenmodell

| Tabelle | Felder (Kern) |
|---|---|
| `repo_link` | `work_item_id`, `provider`, `repo`, `branch`, `mr_iid`, `mr_url`, `spec_version_id`, `state` |
| `task_progress` | `spec_task_id`, `status` (`OPEN`, `IN_PROGRESS`, `DONE`), `source` (`REPO`, `MANUAL`), `evidence_url`, `updated_at` |
| `handoff_question` | `work_item_id`, `question`, `asked_by`, `answer`, `answered_by`, `answered_at` |

## 6. Akzeptanzkriterien

```gherkin
Szenario: Handoff nach Freigabe
  Angenommen Projekt PROJ ist mit einem GitLab-Repo verbunden
  Und die Spec von PROJ-347 erfüllt Gate 1
  Dann sind die freigegebenen OpenSpec-Dateien als versioniertes Paket und über lesendes MCP abrufbar
  Und SpecLab legt weder Branch noch Commit noch Merge Request an
  Und es wird kein lokaler Prozess beim Entwickler gestartet

Szenario: Agent liest die Spec über MCP
  Angenommen ein Entwickler hat ein API-Token für Projekt PROJ
  Wenn sein Coding-Agent get_spec("PROJ-347") aufruft
  Dann erhält er die freigegebene Spec mit Szenarien und Entscheidungen
  Und der Zugriff steht im Audit

Szenario: Kein Zugriff auf fremde Projekte
  Angenommen das Token gehört Tom, der kein Mitglied von SECRET ist
  Wenn get_spec("SECRET-1") aufgerufen wird
  Dann meldet der MCP-Server "nicht gefunden"

Szenario: Rückfrage des Entwicklers
  Wenn der Entwickler in SpecLab fragt "Gilt der Retry auch für SEPA?"
  Dann sieht die RE-Rolle von PROJ die Frage in der Inbox
  Und nach der Antwort liefert get_spec die Antwort als offene Klärung mit Hinweis "nicht freigegeben"

Szenario: Spec-Drift
  Angenommen der MR basiert auf Spec-Version 2
  Wenn Version 3 freigegeben wird
  Dann bleibt der externe MR unverändert
  Und das Work Item zeigt "Umsetzung basiert auf älterer Spec-Version", bis die Zuordnung aktualisiert ist

Szenario: Keine Coding- oder Schreibwerkzeuge
  Wenn ein Client über MCP Codeerzeugung, Shell-Ausführung oder einen Repository-Schreibvorgang anfordert
  Dann steht dafür kein Werkzeug zur Verfügung
  Und SpecLab führt keine solche Aktion aus
```

## 7. Risiken

- **Veraltete Spec-Pakete:** Versions-IDs und sichtbare Drift-Hinweise zeigen, wenn die lokale Umsetzung auf einem älteren Stand basiert.
- **Konflikte im `openspec/`-Ordner** bei parallelen Specs auf dieselbe Capability. Delta-Specs je Change vermeiden das weitgehend; Konsolidierung (`/opsx:archive`) bleibt Aufgabe des Teams.
- **MCP ist noch jung;** Clients unterstützen OAuth unterschiedlich. Bearer-Token als Basis, OAuth als Zusatz.

## 8. Abgrenzung für die Umsetzung

- Zunächst GitLab gemäß Projekt-Repo-Design; weitere Hoster sind spätere Erweiterungen mit derselben lesenden Grenze.
- Der Archiv-Schritt im Repository liegt beim Entwickler; eine spätere Archivfunktion in SpecLab darf nur SpecLab-interne Spec-Artefakte ändern.
