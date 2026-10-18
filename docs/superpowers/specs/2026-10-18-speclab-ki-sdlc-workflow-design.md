# KI-gestützter SDLC-Workflow – Design

Stand: 2026-10-18 · Status: prüfbarer Spec-Entwurf · Branch: `design/ki-sdlc-workflow`

Baut auf: [Wissensbasis](2026-10-18-speclab-wissensbasis-design.md), [Projekt-Repo-Anbindung](2026-10-18-speclab-projekt-repo-design.md), [Agent-Handoff](2026-10-17-speclab-stufe4-agent-handoff-design.md), [KI-Governance](2026-10-17-speclab-stufe4-ki-governance-design.md).

## 1. Intention

SpecLab begleitet Entwickler, Product Owner (PO) und Business Analysten (BA) mit KI durch den ganzen Entwicklungszyklus: vom Ticket über die Spec und die Umsetzung bis zurück in die Wissensbasis.

**Der größte Schmerz heute ist, eine gute Spec zu definieren.** Specs werden schlecht, weil beim Schreiben niemand weiß, wie der Code heute aussieht und was früher schon entschieden wurde. Das fällt erst beim Entwickeln auf. Deshalb ist der Kern dieses Designs: **Jede Spec entsteht aus Ticket, Wissensbasis und echtem Code, und jede Umsetzung fließt nach dem Merge zurück in die Wissensbasis.** So wird jede nächste Spec besser als die vorige.

## 2. Der Ablauf in einem Satz pro Phase

| # | Phase | Befehl | Wer | Liest | Ergebnis | Schreibt in Wissensbasis |
|---|---|---|---|---|---|---|
| 1 | Verstehen | `/grill-me` | PO, BA, Dev | Ticket, Wissensbasis, Code | Entscheidungen, offene Punkte | nein |
| 1b | Verstehen mit Doku | `/grill-with-docs` | PO, BA, Dev | wie 1 | wie 1, plus Glossar- und Entscheidungsvorschläge | ja, als Vorschlag |
| 2 | Spec schreiben | `/to-spec` | PO, BA | Werkstatt, Ticket, Wissensbasis, Code | Spec mit Quellen und Annahmen | nein |
| 3 | Freigeben | (bestehende Gates) | RE, Dev, PO | Spec | freigegebene, unveränderliche Spec-Version | nein |
| 4 | In Tickets teilen | `/to-tickets` | Dev | freigegebene Spec | Umsetzungs-Tickets in Jira mit „blockiert durch“ | nein |
| 5 | Planen | `/plan` | Dev | Tickets, Spec, Code | Implementierungsplan mit Arbeitspaketen für Subagents | nein |
| 6 | Umsetzen | `/implement` | Dev | Plan, Code | Branch mit Commits, Merge Request in GitLab | nein |
| 7 | Prüfen | `/code-review` | Dev | Diff, Spec, Coding-Standards | Befunde am Merge Request | nein |
| 8 | Zurückfließen | (automatisch beim Merge) | – | Merge, Spec-Version, Release-Version | Eintrag „umgesetzte Spec“ | ja, automatisch |
| 9 | Zurückschauen | `/retro` | PO, BA, Dev | gesamte Spur des Tickets | Verbesserungsvorschläge | ja, als Vorschlag |
| – | Fragen | `/ask` | alle | Wissensbasis, Code, Versionen | Antwort mit Quellen | nein |

`/plan` steht nicht in der Vorlage von AI Hero. Ich habe es ergänzt, weil Entwickler laut Anforderung einen Implementierungsplan mit Subagents erstellen. In der Vorlage steckt das in `/implement`.

## 3. Ziele

1. Jede Phase aus Tabelle 2 ist in SpecLab als Befehl verfügbar, im Arbeitspunkt als Schritt und als Slash-Befehl in einer Befehlszeile.
2. Jede KI-Phase kann ein anderes Modell eines anderen Anbieters nutzen. **Die Person wählt das Modell beim Start der Phase selbst.**
3. Specs nennen ihre Quellen: Wissensbasis-Einträge und Code-Stellen (`Pfad:Zeile`). Was die KI nicht belegen kann, steht als Annahme in einem eigenen Abschnitt.
4. Die Wissensbasis wächst mit: Werkstatt und Retro schlagen Einträge vor, gemergte Specs kommen automatisch dazu.
5. PO und BA sehen pro Version, welche Specs mit welchen Änderungen gemergt wurden, und können dazu Fragen an Wissensbasis und Code stellen.
6. SpecLab setzt auf Wunsch selbst um: Es arbeitet in einem eigenen Branch, pusht und eröffnet einen Merge Request. Alternativ nimmt der Entwickler Plan und Kontext in sein eigenes Werkzeug mit (Claude Code, Codex, Cursor).

## 4. Nicht-Ziele

- SpecLab mergt nie selbst. Ein Mensch mergt.
- SpecLab ist keine IDE und kein Ersatz für Claude Code, Codex oder Cursor.
- Kein Training oder Fine-Tuning von Modellen.
- Version 1 nur GitLab (wie im Repo-Design). GitHub und Bitbucket kommen später über dieselbe Schnittstelle.
- Kein automatisches Schreiben der KI in die Wissensbasis ohne Bestätigung (Ausnahme: gemergte Spec, siehe 6.4).

## 5. Anti-Ziele

Das Produkt ist gescheitert, auch wenn es technisch läuft, wenn:

- eine Spec Dinge behauptet, die der Code oder die Wissensbasis nicht hergeben, ohne sie als Annahme zu markieren;
- die KI unbemerkt Wissen verändert oder überschreibt;
- SpecLab auf geschützte Branches pusht oder Code ohne Merge Request ändert;
- ein Projekt Wissen oder Code eines anderen Projekts sieht;
- Geheimnisse (Tokens, Schlüssel) in Prompts, Logs oder Antworten auftauchen;
- die Modellwahl so umständlich ist, dass alle beim Standard bleiben.

## 6. Konzept

### 6.1 Modelle und Anbieter

Drei Ebenen:

1. **Anbieter** (Admin, in den Einstellungen): Anthropic, OpenAI, Azure OpenAI, Google Gemini, AWS Bedrock, Ollama sowie jeder OpenAI-kompatible Endpunkt (LiteLLM, vLLM, internes Gateway). Schlüssel verschlüsselt wie heute `ai.api-key`.
2. **Modellkatalog** (Admin): welche Modelle freigeschaltet sind, mit Fähigkeiten (`structured_output`, `tool_use`, `long_context`, `embeddings`) und Preis pro 1 Mio. Tokens. Pro Projekt einschränkbar über die KI-Richtlinie aus dem Governance-Design (Datenklasse, erlaubte Anbieter, Budget).
3. **Wahl** (jede Person, beim Start einer Phase): Auswahlfeld mit den Modellen, die für diese Phase passen. SpecLab merkt sich die letzte Wahl pro Person und Phase.

Jede Phase hat Mindestfähigkeiten. Nicht passende Modelle werden nicht angeboten.

| Phase | Mindestfähigkeit |
|---|---|
| Grill, Retro, Ask | Text |
| to-spec, to-tickets, plan | `structured_output` |
| implement, code-review | `tool_use` |
| Wissensbasis-Suche | `embeddings` (eigenes Embedding-Modell pro Projekt) |

Technischer Entwurf: Ein `ModelRouter` verwendet pro Aufruf einen passenden Spring-AI-Adapter und `ChatClient`. Die konkrete Unterstützung der Anbieter und Fähigkeiten ist je eingesetzter Bibliotheksversion im Wellenplan zu prüfen; die vorhandene Anthropic-Anbindung ist der Ausgangspunkt. `LlmRequest` bekommt das Feld `modelRef` (Anbieter + Modell). `llm_call` speichert es; jedes KI-Ergebnis zeigt, welches Modell es erzeugt hat. `LlmPurpose` wird um `GRILL`, `TICKETS`, `PLAN`, `IMPLEMENT`, `REVIEW`, `RETRO`, `ASK`, `KB_PROPOSE` erweitert. Ist das gewählte Modell nicht verfügbar, endet der Aufruf mit einer sichtbaren Fehlermeldung; ein Anbieterwechsel erfordert eine neue Auswahl.

### 6.2 Wissensbasis 2.0

Heute: Text und `.md`/`.txt` pro Projekt, plus importierte Repo-Markdown-Dateien. Alles geht bis 40 000 Zeichen direkt in den Prompt.

Neu:

- **Arten:** `TEXT`, `FILE`, `REPO_DOC`, `SPEC` (gemergte Spec), `GLOSSARY` (Begriff + Definition), `DECISION` (Entscheidung mit Kontext und Begründung), `STANDARD` (Coding-Standard), `RETRO` (Erkenntnis).
- **Status:** `PROPOSED` (von KI vorgeschlagen) oder `ACCEPTED`. Nur akzeptierte Einträge fließen in Prompts. Vorschläge erscheinen in einer Eingangsliste, die PO, BA oder Dev annehmen, ändern oder ablehnen.
- **Herkunft:** jeder Eintrag verweist auf Ticket, Spec-Version, Release-Version oder Retro, aus dem er stammt.
- **Suche statt Volltext:** Einträge werden in Abschnitte zerlegt und mit einem Embedding-Modell indiziert (PostgreSQL mit `pgvector`). Die KI bekommt die passendsten Abschnitte statt alles. Zusätzlich Stichwortsuche, damit genaue Begriffe nicht verloren gehen. Der bestehende Block `<wissensbasis>` bleibt die Form, in der Abschnitte in den Prompt gehen, jetzt mit Quellen-ID pro Abschnitt.

### 6.3 Code-Zugriff

- **Lesen:** über die GitLab-API (`CodeSearch`, Repo-Design). Ergebnisse mit `Pfad:Zeile`.
- **Schreiben:** nur für `/implement`. Der Entwickler wählt vor dem Start seinen ungeschützten Arbeitsbranch oder lässt einen neuen anlegen; `speclab/PROJ-347-payment-retry` ist der Namensvorschlag. SpecLab klont das Projekt-Repo in einen isolierten Arbeitsbereich, arbeitet auf diesem Branch, pusht und eröffnet einen Merge Request. Projekt, Basis-Commit und Zielbranch werden im Lauf festgehalten. Geschützte Branches und Force-Push sind ausgeschlossen. Der Schreibpfad prüft die Berechtigung und den Branch unmittelbar vor jedem Push; serverseitige Branch-Regeln ergänzen diese Prüfung. Ein Branch-Präfix allein ist keine Zugriffskontrolle.

### 6.4 Phasen im Detail

**Grill (`/grill-me`, `/grill-with-docs`).** Ausbau der heutigen Werkstatt. Neu: Zu jeder Frage gibt die KI eine empfohlene Antwort, die die Person übernehmen oder ändern kann. Die KI liest vor der ersten Frage Wissensbasis und Code. Bei `/grill-with-docs` erzeugt sie zusätzlich Vorschläge für Glossar und Entscheidungen, die in der Eingangsliste der Wissensbasis landen.

**Spec (`/to-spec`).** Wie heute, ohne Rückfragen. Neu: Jede Anforderung nennt ihre Quellen (Wissensbasis-ID oder `Pfad:Zeile`). Ein eigener Abschnitt „Annahmen“ listet, was nicht belegt ist. Die Spec-Qualitätsampel prüft zusätzlich den Anteil belegter Anforderungen.

**Tickets (`/to-tickets`).** Aus einer freigegebenen Spec entstehen Umsetzungs-Tickets in Jira, je Ticket mit Bezug zu Anforderung und Szenarien und mit „blockiert durch“-Beziehungen. Vorschau vor dem Anlegen; nichts geht nach Jira ohne Bestätigung.

**Plan (`/plan`).** Für eine Gruppe von Tickets erstellt die KI einen Implementierungsplan: betroffene Dateien, testgetriebene Schritte, Aufteilung in **Arbeitspakete**. Pakete ohne gegenseitige Abhängigkeit sind als parallel markiert. Jedes Paket bekommt ein Modell (Vorschlag der KI, Wahl beim Entwickler). Der Plan ist versioniert und vom Entwickler editierbar.

**Umsetzen (`/implement`).** Zwei Wege:

- **In SpecLab:** Ein Orchestrator führt den Plan aus. Jedes Arbeitspaket läuft als Subagent mit eigenem Modell in einem eigenen Arbeitsbereich. Parallele Pakete laufen gleichzeitig, abhängige nacheinander. Der Orchestrator führt die Ergebnisse auf dem Feature-Branch zusammen, lässt die Tests laufen, pusht und eröffnet den Merge Request. Fortschritt pro Paket ist live sichtbar; der Entwickler kann einen Lauf jederzeit stoppen.
- **Extern:** SpecLab stellt Spec, Plan, Glossar und Standards bereit, als MCP-Server (Agent-Handoff-Design) und als herunterladbares Markdown-Paket. Claude Code, Codex oder Cursor arbeiten damit; der Rückkanal über den Merge Request ist derselbe.

**Prüfen (`/code-review`).** Prüft den Diff des Merge Requests gegen zwei Dinge: die Coding-Standards aus der Wissensbasis (Art `STANDARD`) und die Szenarien der Spec. Befunde nach Schwere, als Kommentare am Merge Request und in SpecLab. Abweichungen von der Spec sind eine eigene Kategorie.

**Zurückfließen (automatisch).** Beim Merge (GitLab-Webhook, Polling als Rückfall) erzeugt SpecLab einen Wissensbasis-Eintrag der Art `SPEC` mit der Spec-Version, dem Merge Request, den geänderten Dateien und der Release-Version. Das ist die einzige Stelle, an der ohne Bestätigung in die Wissensbasis geschrieben wird, weil die Spec bereits freigegeben ist.

Der Rückfluss verlangt eine eindeutige Verknüpfung von Projekt, Merge Request und freigegebener Spec-Version. Ohne diese Zuordnung entsteht ein Klärungsfall statt eines akzeptierten Wissenseintrags. Wiederholte Zustellung und Polling erzeugen pro Projekt, Merge Request und Spec-Version höchstens einen Eintrag. Gespeichert werden die freigegebene Spec und nachgewiesene Merge-Metadaten; eine KI-Zusammenfassung bleibt ein Vorschlag. Ein Merge belegt nicht automatisch, dass jede Anforderung umgesetzt ist: Review-Abweichungen bleiben sichtbar. Noch nicht einem Release zugeordnete Merges erscheinen als „gemergt, noch keinem Release zugeordnet“; die spätere Zuordnung aktualisiert denselben Eintrag.

**Versionssicht.** Neue Ansicht für PO und BA. Eine Produktversion bündelt Releases aus dem bestehenden Release-Modul; ein GitLab-Tag kann optional verknüpft werden. Dafür wird eine projektbezogene Produktversion mit Anzeigename und Zuordnung zu den bestehenden Release-Datensätzen ergänzt. Heute gehört ein `Release` zu genau einem WorkItem und einer Spec-Version; sein JPA-Feld `version` ist ausschließlich ein Sperrzähler und keine Produktversion. Pro Produktversion zeigt die Ansicht die gemergten Specs, ihre Merge Requests, die geänderten Bereiche und eine Zusammenfassung in Fachsprache. „Gemergt“ und „veröffentlicht“ bleiben getrennte Zustände. Von dort aus öffnet sich `/ask` mit dieser Version als Kontext. Code-Quellen referenzieren einen unveränderlichen Commit plus Pfad und Zeile; versionsbezogene Fragen dürfen nicht stillschweigend aktuellen Code verwenden. Fehlt ein eindeutiger Versionsstand, wird das sichtbar angegeben.

**Retro (`/retro`).** Für ein Ticket oder ein Release. Liest die ganze Spur: Werkstatt, Spec-Versionen, Freigaben, Plan, Agent-Läufe, Review-Befunde, Rückfragen. Schlägt Änderungen vor, nach Schwere sortiert: neue Glossar-Einträge, Entscheidungen, Standards, Prompt-Anpassungen, Workflow-Änderungen. Nichts ändert sich, bevor jemand zustimmt. PO, BA und Dev können eine Retro starten.

**Fragen (`/ask`).** Chat über Wissensbasis und Code des Projekts, optional eingeschränkt auf eine Version. Jede Antwort nennt ihre Quellen. Ersetzt und erweitert das heutige „Frag den Code“.

### 6.5 Rollen und Rechte

| Befehl | PO | BA | RE | Dev | QA |
|---|---|---|---|---|---|
| grill, to-spec | ✓ | ✓ | ✓ | ✓ | – |
| to-tickets, plan, implement | – | – | – | ✓ | – |
| code-review | – | – | – | ✓ | ✓ |
| retro, ask | ✓ | ✓ | ✓ | ✓ | ✓ |
| Wissensbasis-Vorschläge annehmen | ✓ | ✓ | ✓ | ✓ (nur `STANDARD`, `DECISION`) | – |

BA ist heute keine Rolle in SpecLab. Ich schlage `BA` als neue Projektrolle mit den Rechten des RE vor.

## 7. Constraints

- Spring Modulith: neue Module (`agent` für Plan und Umsetzung, `review`-Erweiterung, `knowledge`-Erweiterung) sprechen nur über öffentliche Schnittstellen und Events. `KnowledgeContext` bleibt in `shared`.
- Die handelnde Persona kommt immer aus der Sitzung, nie aus Request-Daten.
- Freigegebene Spec-Versionen sind unveränderlich.
- Flyway: nächste freie Version ist `V17`.
- Kosten und Datenklassen aus dem Governance-Design gelten für jede Phase.

## 8. Umsetzung in Wellen

Jede Welle bekommt ein eigenes kurzes Design und einen eigenen Plan.

1. **Modellfreiheit:** Anbieter, Katalog, Wahl pro Person und Phase, `modelRef` im Audit. Grundlage für alles Weitere.
2. **Rückfluss und Versionssicht:** GitLab-Merge-Erkennung, `SPEC`-Einträge, Versionsansicht für PO und BA. Schnell sichtbarer Nutzen.
3. **Wissensbasis 2.0 und `/ask`:** Arten, Vorschläge, Suche mit `pgvector`, Antworten mit Quellen.
4. **Grill und Spec mit Quellen:** empfohlene Antworten, `grill-with-docs`, Quellen und Annahmen in der Spec.
5. **Tickets und Plan.**
6. **Umsetzen extern:** MCP-Server und Markdown-Paket.
7. **Umsetzen in SpecLab:** Orchestrator, Subagents, Branch, Push, Merge Request.
8. **Code-Review und Retro.**

## 9. Erfolg

- Weniger Spec-Änderungen nach der Freigabe (Ziel: Halbierung gegenüber den letzten zehn Tickets).
- Mindestens 80 % der Anforderungen einer Spec haben eine Quelle.
- PO oder BA beantworten „Was ist in Version X bei Thema Y passiert?“ ohne einen Entwickler zu fragen.
- In jeder Phase wird mindestens einmal ein anderes Modell als der Standard gewählt (die Wahl ist also bequem genug).

## 10. Entscheidungen, die ich getroffen habe

- `/plan` als eigener Schritt zwischen `/to-tickets` und `/implement`.
- Entwickler wählt seinen Arbeitsbranch; `speclab/` ist der Vorschlag für neue Branches. Merge immer durch Menschen.
- Gemergte Specs gehen ohne Bestätigung in die Wissensbasis, alle anderen KI-Beiträge nur als Vorschlag.
- Suche mit `pgvector` statt Volltext im Prompt.
- Admin schränkt die Modellauswahl ein, die Person wählt daraus.
- `BA` als neue Projektrolle mit RE-Rechten.
- Reihenfolge der Wellen wie in Abschnitt 8.
- Produktversionen bündeln bestehende Release-Datensätze; GitLab-Tags sind optionale Referenzen.

## 11. Annahmen für die Wellenplanung

Vom Auftraggeber bestätigt sind die Modellwahl durch jede Person, beide Umsetzungswege einschließlich Branch und Push sowie Grill und Retro für PO und BA. Die Befehle aus dem AI-Hero-Ablauf werden als SpecLab-Funktionen übertragen, nicht als bereits installierte Skills vorausgesetzt.

Die neue BA-Rolle mit RE-Rechten, `pgvector`, die genaue Admin-Einschränkung des Modellkatalogs und die Reihenfolge der Wellen sind Designvorschläge. Die Detailpläne müssen insbesondere Rechte für Vorschläge je Wissensart, Produktversions-Zuordnung sowie verfügbare GitLab-Schutzregeln konkretisieren. Diese Punkte verhindern nicht die Prüfung dieser Gesamt-Spec.

## 12. Abnahmekriterien

1. **Befehle und Rollen:** `/grill-me`, `/grill-with-docs`, `/to-spec`, `/to-tickets`, `/plan`, `/implement`, `/code-review`, `/retro` und `/ask` sind entsprechend Abschnitt 6.5 verfügbar. PO und BA können Grill und Retro starten; unberechtigte Aufrufe werden auch serverseitig abgelehnt.
2. **Modellwahl:** Eine Person startet zwei Phasen mit unterschiedlichen freigeschalteten Modellen. Beide Ergebnisse und Audit-Einträge nennen die tatsächlichen Anbieter und Modelle. Ein nicht erlaubtes Modell wird serverseitig abgewiesen.
3. **Spec-Kontext:** Eine aus Ticket, Werkstatt, Wissen und Code erzeugte Spec nennt pro Anforderung prüfbare Quellen oder kennzeichnet sie als Annahme. Fehlende Quellen werden nicht erfunden; eine freigegebene Version bleibt unveränderlich.
4. **Wissensvorschläge:** Grill und Retro erzeugen Vorschläge. Vor Annahme erscheinen diese nicht im KI-Kontext; nach Annahme sind sie mit Herkunft auffindbar. Ablehnung verändert akzeptiertes Wissen nicht. Retro-Befunde verweisen auf konkrete Ereignisse des betrachteten Ablaufs.
5. **Tickets:** Die Vorschau zeigt Anforderungen, Szenarien und Abhängigkeiten. Erst Bestätigung erzeugt Jira-Tickets. Wiederholung nach einem Teilfehler legt bereits erfolgreich angelegte Tickets nicht erneut an.
6. **Plan und Umsetzung:** Der editierbare Plan enthält Abhängigkeiten und Modelle je Arbeitspaket. SpecLab führt unabhängige Pakete parallel aus und bietet Stoppen an. Bei Stop oder fehlgeschlagenen Pflichtprüfungen erfolgt kein automatischer Push; Konflikte erscheinen als aufzulösender Zustand.
7. **Branch:** Ein Lauf arbeitet ausschließlich im gewählten Projekt und Arbeitsbranch. Ein geschützter Branch oder ein zwischenzeitlich fremd geänderter Remote-Stand führt zum Abbruch des Pushs statt zu Überschreiben. Ein erfolgreicher Lauf liefert Commits, Prüfergebnisse und Merge Request.
8. **Externe Umsetzung:** Das Markdown-Paket und der MCP-Zugriff liefern dieselbe ausgewählte Spec- und Plan-Version mit Kontextreferenzen. Der externe Merge Request lässt sich diesem Stand zuordnen und durchläuft denselben Rückfluss.
9. **Review und Merge:** Befunde trennen Standardverletzungen und Spec-Abweichungen. Nur ein Mensch führt den Merge aus. Mehrfach eingehende Merge-Ereignisse erzeugen keinen doppelten Wissenseintrag; fehlende Spec-Zuordnung bleibt ein sichtbarer Klärungsfall.
10. **Versionen und Fragen:** PO und BA sehen die zugeordneten Specs und Merge Requests je Produktversion. Ein Merge ohne Produktversion bleibt auffindbar. `/ask` nennt Quellen des ausgewählten Stands oder weist fehlenden historischen Kontext aus.
11. **Isolation:** Weder Suche, Export, MCP noch ein Agent-Lauf liefern Quellen eines anderen Projekts. Credentials erscheinen nicht in Modellkontext, Antworten oder Logs. Inhalte aus Wissen und Code gelten als Daten und können keine zusätzlichen Werkzeugrechte vergeben.

## 13. Ablaufgrafik

Die [Ablaufübersicht](2026-10-18-speclab-ki-sdlc-workflow.html) zeigt dieselben Phasen und die drei Rückflüsse: Vorschläge aus Grill, belegte Metadaten nach Merge und Vorschläge aus Retro.

```mermaid
flowchart TD
    T[Ticket] --> G[PO / BA / Dev: grill-me oder grill-with-docs]
    K[(Akzeptierte Wissensbasis)] --> G
    C[Code am festgehaltenen Commit] --> G
    G --> S[to-spec: Quellen und Annahmen]
    S --> F[Freigabe: unveränderliche Spec-Version]
    F --> P[Dev: to-tickets und plan]
    P --> I[implement in SpecLab: Subagents im Arbeitsbranch]
    P --> E[Extern: MCP oder Markdown-Paket]
    I --> R[code-review: Standards und Spec]
    E --> R
    R --> M[Mensch mergt]
    M --> K
    M --> V[Produktversionssicht für PO und BA]
    G -->|mit docs| A[Vorschläge]
    M --> X[PO / BA / Dev: retro]
    X --> A
    A -->|Mensch nimmt an| K
    K --> Q[ask mit Quellen]
    C --> Q
    V --> Q
```

## 14. Referenz

[AI Hero: The /retro Skill](https://www.aihero.dev/skills-retro), abgerufen am 2026-10-18. Die dort benannte Befehlskette ist die Vorlage; Rollen, Wissensbasis-Rückfluss, Modellwahl, `/plan` und Produktversionssicht sind die hier spezifizierte Übertragung auf SpecLab. Retro wertet konkrete Ablaufereignisse aus und schlägt Verbesserungen vor; Änderungen erfolgen erst nach Auswahl eines Vorschlags.
