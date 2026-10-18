# KI-gestützte Spezifikationsarbeit mit lokaler Umsetzung – Design

Stand: 2026-10-18 · Status: prüfbarer Spec-Entwurf · Ablage: `main`

Baut auf: [Wissensbasis](2026-10-18-speclab-wissensbasis-design.md), [Projekt-Repo-Anbindung](2026-10-18-speclab-projekt-repo-design.md), [Agent-Handoff](2026-10-17-speclab-stufe4-agent-handoff-design.md), [KI-Governance](2026-10-17-speclab-stufe4-ki-governance-design.md).

## 1. Intention

SpecLab ist für die Spezifikationsarbeit da: Anforderungen verstehen, Specs erstellen, abstimmen, freigeben und mit Wissen belegen. Die Softwareentwicklung findet ausschließlich lokal beim Entwickler in dessen eigenen Werkzeugen statt. SpecLab schreibt keinen Anwendungscode und startet oder steuert keine Coding-Agenten, auch nicht auf dem Rechner des Entwicklers.

Diese Abgrenzung ersetzt die zuvor vorgesehene Umsetzung in SpecLab. Lesen von Code als Spec-Kontext, die Übergabe freigegebener Specs und das Nachverfolgen extern umgesetzter Specs bleiben Bestandteil des Produkts.

**Der größte Schmerz heute ist, eine gute Spec zu definieren.** Specs werden schlecht, weil beim Schreiben niemand weiß, wie der Code heute aussieht und was früher schon entschieden wurde. Das fällt erst beim Entwickeln auf. Deshalb ist der Kern dieses Designs: **Jede Spec entsteht aus Ticket, Wissensbasis und echtem Code, und jede Umsetzung fließt nach dem Merge zurück in die Wissensbasis.** So wird jede nächste Spec besser als die vorige.

## 2. Der Ablauf in einem Satz pro Phase

| # | Phase | Befehl | Wer | Liest | Ergebnis | Schreibt in Wissensbasis |
|---|---|---|---|---|---|---|
| 1 | Verstehen | `/grill-me` | PO, BA, Dev | Ticket, Wissensbasis, Code | Entscheidungen, offene Punkte | nein |
| 1b | Verstehen mit Doku | `/grill-with-docs` | PO, BA, Dev | wie 1 | wie 1, plus Glossar- und Entscheidungsvorschläge | ja, als Vorschlag |
| 2 | Spec schreiben | `/to-spec` | PO, BA | Werkstatt, Ticket, Wissensbasis, Code | Spec mit Quellen und Annahmen | nein |
| 3 | Freigeben | (bestehende Gates) | RE, Dev, PO | Spec | freigegebene, unveränderliche Spec-Version | nein |
| 4 | In Tickets teilen | `/to-tickets` | Dev | freigegebene Spec | Umsetzungs-Tickets in Jira mit „blockiert durch“ | nein |
| 5 | Spec übergeben | Export / lesendes MCP | Dev | freigegebene Spec, Szenarien, Kontext | versioniertes Spec-Paket für das lokale Werkzeug | nein |
| extern | Planen, umsetzen, prüfen | `/plan`, `/implement`, `/code-review` im lokalen Werkzeug, soweit dort verfügbar | Dev | Spec-Paket, lokaler Code | lokal erstellter und geprüfter Code; Entwickler erstellt Branch, Commits und Merge Request | nein |
| 8 | Zurückfließen | (automatisch beim Merge) | – | Merge, Spec-Version, Release-Version | Eintrag „umgesetzte Spec“ | ja, automatisch |
| 9 | Zurückschauen | `/retro` | PO, BA, Dev | gesamte Spur des Tickets | Verbesserungsvorschläge | ja, als Vorschlag |
| – | Fragen | `/ask` | alle | Wissensbasis, Code, Versionen | Antwort mit Quellen | nein |

Die externe Phase ist nur zur Einordnung dargestellt. `/plan`, `/implement` und `/code-review` sind keine SpecLab-Befehle. Lokale Werkzeuge und etwaige lokale Subagents werden ausschließlich vom Entwickler gewählt und gestartet.

## 3. Ziele

1. Die SpecLab-Phasen aus Tabelle 2 sind im Arbeitspunkt erreichbar; Grill, Spec-Erstellung, Ticket-Ableitung, Retro und Fragen zusätzlich als Slash-Befehle. Die lokale Entwicklung ist kein ausführbarer SpecLab-Schritt.
2. Jede KI-Phase kann ein anderes Modell eines anderen Anbieters nutzen. **Die Person wählt das Modell beim Start der Phase selbst.**
3. Specs nennen ihre Quellen: Wissensbasis-Einträge und Code-Stellen (`Pfad:Zeile`). Was die KI nicht belegen kann, steht als Annahme in einem eigenen Abschnitt.
4. Die Wissensbasis wächst mit: Werkstatt und Retro schlagen Einträge vor, gemergte Specs kommen automatisch dazu.
5. PO und BA sehen pro Version, welche Specs mit welchen Änderungen gemergt wurden, und können dazu Fragen an Wissensbasis und Code stellen.
6. Der Entwickler nimmt die freigegebene Spec mit Szenarien und Kontext per Download oder lesendem MCP in sein lokales Werkzeug mit (z. B. Claude Code, Codex oder Cursor). SpecLab liefert die Anforderungen; Planung, Programmierung und Tests verantwortet der Entwickler lokal.

## 4. Nicht-Ziele

- SpecLab erzeugt weder Anwendungscode noch Implementierungs-Patches, führt keine Builds oder Tests des Zielprojekts aus und orchestriert keine Coding-Agenten.
- SpecLab legt keine Repository-Branches, Commits oder Merge Requests an, pusht nicht und mergt nicht. Auch Spec-Dateien übernimmt der Entwickler selbst in sein Repository.
- SpecLab ist keine IDE und kein Ersatz für Claude Code, Codex oder Cursor.
- Kein Training oder Fine-Tuning von Modellen.
- Version 1 nur GitLab (wie im Repo-Design). GitHub und Bitbucket kommen später über dieselbe Schnittstelle.
- Kein automatisches Schreiben der KI in die Wissensbasis ohne Bestätigung (Ausnahme: gemergte Spec, siehe 6.4).

## 5. Anti-Ziele

Das Produkt ist gescheitert, auch wenn es technisch läuft, wenn:

- eine Spec Dinge behauptet, die der Code oder die Wissensbasis nicht hergeben, ohne sie als Annahme zu markieren;
- die KI unbemerkt Wissen verändert oder überschreibt;
- SpecLab Code erzeugt, einen Schreibzugriff auf das Ziel-Repository ausführt oder eine lokale Code-Ausführung anstößt;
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
| to-spec, to-tickets | `structured_output` |
| Wissensbasis-Suche | `embeddings` (eigenes Embedding-Modell pro Projekt) |

Technischer Entwurf: Ein `ModelRouter` verwendet pro Aufruf einen passenden Spring-AI-Adapter und `ChatClient`. Die konkrete Unterstützung der Anbieter und Fähigkeiten ist je eingesetzter Bibliotheksversion im Wellenplan zu prüfen; die vorhandene Anthropic-Anbindung ist der Ausgangspunkt. `LlmRequest` bekommt das Feld `modelRef` (Anbieter + Modell). `llm_call` speichert es; jedes KI-Ergebnis zeigt, welches Modell es erzeugt hat. `LlmPurpose` wird um `GRILL`, `TICKETS`, `RETRO`, `ASK`, `KB_PROPOSE` erweitert. Es gibt keine Modellwahl für Coding-Läufe in SpecLab. Ist das gewählte Modell nicht verfügbar, endet der Aufruf mit einer sichtbaren Fehlermeldung; ein Anbieterwechsel erfordert eine neue Auswahl.

### 6.2 Wissensbasis 2.0

Heute: Text und `.md`/`.txt` pro Projekt, plus importierte Repo-Markdown-Dateien. Alles geht bis 40 000 Zeichen direkt in den Prompt.

Neu:

- **Arten:** `TEXT`, `FILE`, `REPO_DOC`, `SPEC` (gemergte Spec), `GLOSSARY` (Begriff + Definition), `DECISION` (Entscheidung mit Kontext und Begründung), `STANDARD` (Coding-Standard), `RETRO` (Erkenntnis).
- **Status:** `PROPOSED` (von KI vorgeschlagen) oder `ACCEPTED`. Nur akzeptierte Einträge fließen in Prompts. Vorschläge erscheinen in einer Eingangsliste, die PO, BA oder Dev annehmen, ändern oder ablehnen.
- **Herkunft:** jeder Eintrag verweist auf Ticket, Spec-Version, Release-Version oder Retro, aus dem er stammt.
- **Suche statt Volltext:** Einträge werden in Abschnitte zerlegt und mit einem Embedding-Modell indiziert (PostgreSQL mit `pgvector`). Die KI bekommt die passendsten Abschnitte statt alles. Zusätzlich Stichwortsuche, damit genaue Begriffe nicht verloren gehen. Der bestehende Block `<wissensbasis>` bleibt die Form, in der Abschnitte in den Prompt gehen, jetzt mit Quellen-ID pro Abschnitt.

### 6.3 Code-Zugriff

- **Lesen:** über die GitLab-API (`CodeSearch`, Repo-Design). Ergebnisse mit `Pfad:Zeile`.
- **Nur lesend:** Die Repository-Anbindung nutzt ausschließlich Leseberechtigungen. SpecLab hält keine Git-Schreibzugangsdaten vor und bietet weder API- noch KI- oder MCP-Werkzeuge zum Erzeugen oder Ändern von Branches, Commits und Merge Requests oder für Push und Merge an. Es gibt keinen ausführbaren Checkout und keinen Zugriff auf eine lokale Shell des Entwicklers.
- **Ausgaben:** Specs enthalten Anforderungen, Szenarien, fachliche Regeln und Quellen. Vorhandene Code-Stellen können zitiert und erklärt werden; Implementierungscode oder anwendbare Code-Patches werden nicht erzeugt. Eine Coding-Anfrage verweist auf die lokale Umsetzung mit dem Spec-Paket.

### 6.4 Phasen im Detail

**Grill (`/grill-me`, `/grill-with-docs`).** Ausbau der heutigen Werkstatt. Neu: Zu jeder Frage gibt die KI eine empfohlene Antwort, die die Person übernehmen oder ändern kann. Die KI liest vor der ersten Frage Wissensbasis und Code. Bei `/grill-with-docs` erzeugt sie zusätzlich Vorschläge für Glossar und Entscheidungen, die in der Eingangsliste der Wissensbasis landen.

**Spec (`/to-spec`).** Wie heute, ohne Rückfragen. Neu: Jede Anforderung nennt ihre Quellen (Wissensbasis-ID oder `Pfad:Zeile`). Ein eigener Abschnitt „Annahmen“ listet, was nicht belegt ist. Die Spec-Qualitätsampel prüft zusätzlich den Anteil belegter Anforderungen.

**Tickets (`/to-tickets`).** Aus einer freigegebenen Spec entstehen Umsetzungs-Tickets in Jira, je Ticket mit Bezug zu Anforderung und Szenarien und mit „blockiert durch“-Beziehungen. Vorschau vor dem Anlegen; nichts geht nach Jira ohne Bestätigung.

**Spec übergeben.** SpecLab stellt die ausgewählte freigegebene Spec-Version, Szenarien, Entscheidungen, Glossar und relevante Standards als herunterladbares Markdown-Paket und über lesende MCP-Ressourcen bereit. Das Paket enthält Versions-IDs und Quellenreferenzen, aber keine generierten Implementierungsdateien. Der Entwickler ruft den Export oder MCP-Zugriff selbst aus seinem lokalen Werkzeug ab. SpecLab startet dadurch keinen Prozess auf seinem Rechner.

**Lokale Entwicklung (außerhalb von SpecLab).** Der Entwickler erstellt lokal seinen Implementierungsplan, schreibt den Code und führt Tests und Code-Review durch. Er kann dafür lokale Coding-Werkzeuge und selbst gesteuerte Subagents verwenden. Branch, Commit, Push und Merge Request entstehen in seinem Entwicklungsablauf. SpecLab stellt keine Oberfläche, API oder Warteschlange zum Starten solcher Arbeiten bereit. Die Namen `/plan`, `/implement` und `/code-review` bezeichnen gegebenenfalls Befehle seines eigenen Werkzeugs.

**Rückfragen zur Spec.** Erkennt der Entwickler bei der Umsetzung eine Lücke, trägt er diese als Rückfrage in SpecLab ein. Eine geänderte Anforderung erzeugt eine neue Spec-Version mit erneuter Freigabe. Externe Review-Befunde können als Nachweise verknüpft werden; SpecLab führt kein eigenes Code-Review aus und veröffentlicht keine Review-Kommentare im Repository.

**Zurückfließen (automatisch).** Beim Merge (GitLab-Webhook, Polling als Rückfall) erzeugt SpecLab einen Wissensbasis-Eintrag der Art `SPEC` mit der Spec-Version, dem Merge Request, den geänderten Dateien und der Release-Version. Das ist die einzige Stelle, an der ohne Bestätigung in die Wissensbasis geschrieben wird, weil die Spec bereits freigegeben ist.

Der Rückfluss verlangt eine eindeutige Verknüpfung von Projekt, Merge Request und freigegebener Spec-Version. Ohne diese Zuordnung entsteht ein Klärungsfall statt eines akzeptierten Wissenseintrags. Wiederholte Zustellung und Polling erzeugen pro Projekt, Merge Request und Spec-Version höchstens einen Eintrag. Gespeichert werden die freigegebene Spec und nachgewiesene Merge-Metadaten; eine KI-Zusammenfassung bleibt ein Vorschlag. Ein Merge belegt nicht automatisch, dass jede Anforderung umgesetzt ist: Review-Abweichungen bleiben sichtbar. Noch nicht einem Release zugeordnete Merges erscheinen als „gemergt, noch keinem Release zugeordnet“; die spätere Zuordnung aktualisiert denselben Eintrag.

**Versionssicht.** Neue Ansicht für PO und BA. Eine Produktversion bündelt Releases aus dem bestehenden Release-Modul; ein GitLab-Tag kann optional verknüpft werden. Dafür wird eine projektbezogene Produktversion mit Anzeigename und Zuordnung zu den bestehenden Release-Datensätzen ergänzt. Heute gehört ein `Release` zu genau einem WorkItem und einer Spec-Version; sein JPA-Feld `version` ist ausschließlich ein Sperrzähler und keine Produktversion. Pro Produktversion zeigt die Ansicht die gemergten Specs, ihre Merge Requests, die geänderten Bereiche und eine Zusammenfassung in Fachsprache. „Gemergt“ und „veröffentlicht“ bleiben getrennte Zustände. Von dort aus öffnet sich `/ask` mit dieser Version als Kontext. Code-Quellen referenzieren einen unveränderlichen Commit plus Pfad und Zeile; versionsbezogene Fragen dürfen nicht stillschweigend aktuellen Code verwenden. Fehlt ein eindeutiger Versionsstand, wird das sichtbar angegeben.

**Retro (`/retro`).** Für ein Ticket oder ein Release. Liest Werkstatt, Spec-Versionen, Freigaben, Rückfragen und ausdrücklich verknüpfte externe Nachweise. Lokale Agent-Sitzungen werden nicht automatisch eingesammelt oder gesteuert. Ziel sind bessere Anforderungen und besserer Spec-Kontext: Vorschläge für Glossar, Entscheidungen, relevante Standards und Spec-Prompts. Retro verändert weder Anwendungscode noch lokale Entwicklungswerkzeuge. Nichts ändert sich, bevor jemand zustimmt. PO, BA und Dev können eine Retro starten.

**Fragen (`/ask`).** Chat über Wissensbasis und Code des Projekts, optional eingeschränkt auf eine Version. Jede Antwort nennt ihre Quellen. Ersetzt und erweitert das heutige „Frag den Code“.

### 6.5 Rollen und Rechte

| Befehl | PO | BA | RE | Dev | QA |
|---|---|---|---|---|---|
| grill, to-spec | ✓ | ✓ | ✓ | ✓ | – |
| to-tickets | – | – | – | ✓ | – |
| Spec-Export / lesendes MCP | – | – | – | ✓ | ✓ |
| retro, ask | ✓ | ✓ | ✓ | ✓ | ✓ |
| Wissensbasis-Vorschläge annehmen | ✓ | ✓ | ✓ | ✓ (nur `STANDARD`, `DECISION`) | – |

BA ist heute keine Rolle in SpecLab. Ich schlage `BA` als neue Projektrolle mit den Rechten des RE vor. Keine Rolle, auch kein Admin, erhält eine SpecLab-Berechtigung zur Codeerzeugung, Repository-Mutation oder Ausführung lokaler Coding-Werkzeuge.

## 7. Constraints

- Spring Modulith: Spec-, Handoff- und Wissensbasis-Erweiterungen sprechen nur über öffentliche Schnittstellen und Events. `KnowledgeContext` bleibt in `shared`. Ein Modul für Coding-Orchestrierung wird nicht eingeführt.
- Die Grenze zur lokalen Entwicklung wird serverseitig und durch lesende Repository-Zugangsdaten durchgesetzt, nicht nur durch ausgeblendete Schaltflächen oder Prompt-Regeln.
- Bestehende Repository-Schreibpfade sind bei der Umsetzung dieses Designs zu entfernen: `SpecService` ruft heute `openMergeRequest` für Spec-Dateien auf, `ReviewOutcomeListener` ruft `merge` auf. Auch diese Spec-Dateien werden künftig ausschließlich exportiert. Die vorliegende Dokumentänderung selbst deaktiviert diese bestehenden Codepfade noch nicht.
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
5. **Ticket-Ableitung und Spec-Übergabe:** lesender MCP-Server, Markdown-Paket und Rückfragen zur Spec. Bestehende Repository-Schreibpfade entfernen und die Leseberechtigungen durchsetzen.
6. **Spec-Retro:** Erkenntnisse aus Spezifikation und externen Rückmeldungen in die Wissensbasis übernehmen.

Lokale Implementierung, Coding-Agenten und Code-Review sind keine Umsetzungswellen von SpecLab.

## 9. Erfolg

- Weniger Spec-Änderungen nach der Freigabe (Ziel: Halbierung gegenüber den letzten zehn Tickets).
- Mindestens 80 % der Anforderungen einer Spec haben eine Quelle.
- PO oder BA beantworten „Was ist in Version X bei Thema Y passiert?“ ohne einen Entwickler zu fragen.
- In jeder Phase wird mindestens einmal ein anderes Modell als der Standard gewählt (die Wahl ist also bequem genug).

## 10. Entscheidungen, die ich getroffen habe

- SpecLab unterstützt ausschließlich Spezifikationsarbeit und deren Wissensbasis. Codezugriff ist lesend.
- Implementierungsplanung, Code, Tests, Code-Review und Repository-Schreibvorgänge gehören zum lokalen Entwicklungsablauf. SpecLab startet und steuert sie nicht.
- Übergabe per versioniertem Markdown-Paket oder lesendem MCP; Spec-Dateien werden vom Entwickler selbst ins Repository übernommen.
- Gemergte Specs gehen ohne Bestätigung in die Wissensbasis, alle anderen KI-Beiträge nur als Vorschlag.
- Suche mit `pgvector` statt Volltext im Prompt.
- Admin schränkt die Modellauswahl ein, die Person wählt daraus.
- `BA` als neue Projektrolle mit RE-Rechten.
- Reihenfolge der Wellen wie in Abschnitt 8.
- Produktversionen bündeln bestehende Release-Datensätze; GitLab-Tags sind optionale Referenzen.

## 11. Annahmen für die Wellenplanung

Vom Auftraggeber bestätigt sind die Modellwahl durch jede Person sowie Grill und Retro für PO und BA. Die jüngste Vorgabe ersetzt ausdrücklich die frühere Zustimmung zu zwei Umsetzungswegen: SpecLab ist nur für Specs da; Code entsteht ausschließlich lokal beim Entwickler. Die Spec-bezogenen Befehle aus dem AI-Hero-Ablauf werden als SpecLab-Funktionen übertragen. Die Entwicklungsbefehle bleiben außerhalb des Produkts.

Die neue BA-Rolle mit RE-Rechten, `pgvector`, die genaue Admin-Einschränkung des Modellkatalogs und die Reihenfolge der Wellen sind Designvorschläge. Die Detailpläne müssen insbesondere Rechte für Vorschläge je Wissensart und die Produktversions-Zuordnung konkretisieren. Die ausschließlich lokale Codeentwicklung ist eine feste Anforderung, keine offene Option.

## 12. Abnahmekriterien

1. **Befehle und Rollen:** `/grill-me`, `/grill-with-docs`, `/to-spec`, `/to-tickets`, `/retro` und `/ask` sind entsprechend Abschnitt 6.5 verfügbar. PO und BA können Grill und Retro starten. `/plan`, `/implement` und `/code-review` sind in SpecLab nicht ausführbar; auch direkte API- oder MCP-Aufrufe können keine solche Aktion starten.
2. **Modellwahl:** Eine Person startet zwei Phasen mit unterschiedlichen freigeschalteten Modellen. Beide Ergebnisse und Audit-Einträge nennen die tatsächlichen Anbieter und Modelle. Ein nicht erlaubtes Modell wird serverseitig abgewiesen.
3. **Spec-Kontext:** Eine aus Ticket, Werkstatt, Wissen und Code erzeugte Spec nennt pro Anforderung prüfbare Quellen oder kennzeichnet sie als Annahme. Fehlende Quellen werden nicht erfunden; eine freigegebene Version bleibt unveränderlich.
4. **Wissensvorschläge:** Grill und Retro erzeugen Vorschläge. Vor Annahme erscheinen diese nicht im KI-Kontext; nach Annahme sind sie mit Herkunft auffindbar. Ablehnung verändert akzeptiertes Wissen nicht. Retro-Befunde verweisen auf konkrete Ereignisse des betrachteten Ablaufs.
5. **Tickets:** Die Vorschau zeigt Anforderungen, Szenarien und Abhängigkeiten. Erst Bestätigung erzeugt Jira-Tickets. Wiederholung nach einem Teilfehler legt bereits erfolgreich angelegte Tickets nicht erneut an.
6. **Keine Codeerzeugung oder Ausführung:** Eine Aufforderung, ein Feature zu implementieren oder einen Patch zu liefern, führt zum Hinweis auf die lokale Entwicklung und zum Spec-Export. SpecLab erzeugt keine Implementierungsdateien und startet weder Coding-Agenten, lokale Prozesse noch Builds oder Tests des Zielprojekts.
7. **Repository nur lesend:** Die Integration funktioniert mit reinen Leserechten. Freigabe, Handoff und Review-Abschluss legen weder Branches, Commits, Merge Requests noch Kommentare im Repository an und führen keinen Push oder Merge aus. Das gilt auch für Spec-Dateien und Admin-Nutzer.
8. **Lokale Umsetzung:** Das Markdown-Paket und der lesende MCP-Zugriff liefern dieselbe ausgewählte Spec-Version mit Szenarien und Kontextreferenzen. Ein Entwickler kann damit unabhängig von SpecLab lokal arbeiten. Sein extern erstellter Merge Request lässt sich der Spec-Version zuordnen.
9. **Externe Nachweise und Merge:** Externe Review-Befunde können mit der Spec verknüpft werden. SpecLab beobachtet Merge-Ereignisse ausschließlich als Rückkanal. Mehrfach eingehende Ereignisse erzeugen keinen doppelten Wissenseintrag; fehlende Spec-Zuordnung bleibt ein sichtbarer Klärungsfall.
10. **Versionen und Fragen:** PO und BA sehen die zugeordneten Specs und Merge Requests je Produktversion. Ein Merge ohne Produktversion bleibt auffindbar. `/ask` nennt Quellen des ausgewählten Stands oder weist fehlenden historischen Kontext aus.
11. **Isolation:** Weder Suche, Export noch MCP liefern Quellen eines anderen Projekts. Credentials erscheinen nicht in Modellkontext, Antworten oder Logs. Inhalte aus Wissen und Code gelten als Daten und können weder Schreibrechte noch Werkzeugausführung freischalten.

## 13. Ablaufgrafik

Die [Ablaufübersicht](2026-10-18-speclab-ki-sdlc-workflow.html) zeigt dieselben Phasen und die drei Rückflüsse: Vorschläge aus Grill, belegte Metadaten nach Merge und Vorschläge aus Retro.

```mermaid
flowchart TD
    T[Ticket] --> G[PO / BA / Dev: grill-me oder grill-with-docs]
    K[(Akzeptierte Wissensbasis)] --> G
    C[Code am festgehaltenen Commit] --> G
    G --> S[to-spec: Quellen und Annahmen]
    S --> F[Freigabe: unveränderliche Spec-Version]
    F --> P[to-tickets und Spec-Export / lesendes MCP]
    subgraph L[Außerhalb von SpecLab: lokal beim Entwickler]
        E[Planen und Code schreiben] --> R[Tests und Code-Review]
        R --> M[Entwickler: Commit, Push und Merge Request]
    end
    P --> E
    M --> H[Mensch mergt außerhalb von SpecLab]
    H -->|lesender Rückkanal| K
    H --> V[Produktversionssicht für PO und BA]
    G -->|mit docs| A[Vorschläge]
    H --> X[PO / BA / Dev: Spec-Retro]
    X --> A
    A -->|Mensch nimmt an| K
    K --> Q[ask mit Quellen]
    C --> Q
    V --> Q
```

## 14. Referenz

[AI Hero: The /retro Skill](https://www.aihero.dev/skills-retro), abgerufen am 2026-10-18. Die dort benannte Befehlskette dient als Referenz. SpecLab übernimmt die Spezifikationsarbeit und den Wissensrückfluss; Implementierungsplanung, Coding und Code-Review bleiben im lokalen Werkzeug des Entwicklers. Retro wertet konkrete Ablaufereignisse aus und schlägt Verbesserungen für künftige Specs vor; Änderungen erfolgen erst nach Auswahl eines Vorschlags.
