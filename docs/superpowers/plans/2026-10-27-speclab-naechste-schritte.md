# SpecLab – Bestandsaufnahme und nächste Schritte

**Datum:** 2026-10-27 · **Status:** Bestandsaufnahme mit Umsetzungsnachtrag
**Grundlage:** ursprüngliche statische Analyse von Code, Tests und Doku (`docs/07-roadmap.md`, `docs/09-verbesserungen-und-befunde.md`, `TODO.md`). Die nachfolgenden Ergebnisse zum Factory-Spec-Export stehen im Nachtrag am Ende dieser Datei.

---

## 1. Kurzfazit

| Frage | Antwort |
|---|---|
| Ist alles im Backend? | Fachlich weitgehend ja: 23 Module, rund 90 Endpunkte. Es gibt aber **zwei Workflow-Modelle nebeneinander** und eine **Freigabe-API ohne Oberfläche**. Der `factory-spec/v1`-Export wurde inzwischen umgesetzt; offizielle Schemaprüfung und Zielsystem-Import bleiben offen. |
| Ist der Workflow gut? | Der Kern (Workshop → Spec → Review → Gate 1–3 → Ticket-Plan → Retro) ist stimmig. Der **Zustandsraum ist aber verwachsen**: `Stage` hat 13 Werte aus zwei Ausbaustufen, die Workflow-Engine kennt nur Gate 1, und Gate 3 ist noch eine **Demo-Simulation**. |
| Ist das Frontend gut genug? | Technisch solide: Lazy-Routen, React Query in 20 Dateien, axe-Prüfungen, Fehlerzustände. Für **Erstnutzer schwer verständlich**: 15 flache Menüpunkte, drei Platzhalterseiten, doppelte Routen und Begriffe, die nicht zum Ablauf passen. |
| Fehlen Tests? | Ja, gezielt: dünne Abdeckung bei den Gate-Modulen, große ungetestete Seiten im Frontend (`ProjectsPage` mit 495 Zeilen) und **kein einziger End-to-End-Test gegen das echte Backend**. |
| Fehlen Use Cases? | Ja: Incident, Archiv, Trends/Kennzahlen, Benachrichtigungen, Übergabe an Flightdeck/ACTOR, Onboarding eines leeren Projekts, Spec-Vorlagen und SSO. |

---

## 2. Befunde im Detail

### 2.1 Backend und Workflow

| # | Befund | Beleg | Gewicht |
|---|---|---|---|
| B1 | ~~`factory-spec/v1`-Export fehlt.~~ Export und SpecLab-Strukturprüfung inzwischen umgesetzt; offizielles Schema und Flightdeck/ACTOR-Import noch offen. | `TODO.md`; Design-Nachtrag | Folgearbeit |
| B2 | **Zwei Freigabewege.** `approval` bietet `/api/specs/{id}/gate1-approvals`; das Frontend nutzt jedoch die Workflow-Engine (`ApprovalModal`). `ApprovalCard.tsx` hängt nirgends ein. | `features/approval/ApprovalCard.tsx` wird nur im eigenen Test verwendet | Hoch |
| B3 | **Verwachsenes `Stage`-Enum.** Es mischt Stufe-1-Werte (`IMPLEMENTATION`, `DEV_TEST`, `STAGING`, `PRODUCTION`) mit Stufe-2-Werten (`APPROVED`, `IN_DEMO`, `DEMO_DONE`, `IN_ACCEPTANCE`, …). Unklar, welche Werte noch erreichbar sind. | `shared/Stage.java` | Hoch |
| B4 | **Die Workflow-Engine deckt nur Gate 1 ab.** Sie hört auf `SpecSubmitted`, `SpecApproved` und `ChangesRequested`, nicht auf Gate 2 (Abnahme) oder Gate 3 (Release). Vorlagen wie `security-review` steuern also nur den Anfang. | `workflow/application/WorkflowEventListener.java` | Mittel |
| B5 | **Gate 3 ist eine Demo-Simulation.** Ein LLM-Aufruf `DEMO_SIMULATE` spielt Phasen durch, statt einen echten Deploy- oder Release-Nachweis aufzunehmen (Jira-Status, Repo-Tag, CI-Ergebnis). | `release/application/DemoSimulationService.java` | Mittel |
| B6 | **Überholte Kommentare und Codepfade.** Es gibt noch Verweise auf Task-Briefs und einen „scripted“-Modus, obwohl die App keinen mehr hat (`AuditingLlmGateway`, `AiStatus.scripted`). | `release/…/DemoSimulationService.java`, `ai/application/AuditingLlmGateway.java:59` | Niedrig |
| B7 | **Die Jira-Live-Prüfung steht seit Phase D aus.** | `docs/07-roadmap.md:68` | Mittel (braucht Zugangsdaten) |
| B8 | **Der k6-Lasttest ist nicht in der CI.** | `docs/07-roadmap.md:73` | Niedrig |

### 2.2 Frontend und Verständlichkeit

| # | Befund | Beleg | Gewicht |
|---|---|---|---|
| F1 | **Flache Navigation mit 15 Einträgen**, ohne Gruppen nach Rolle oder Arbeitsschritt. Persönliches (Mein Tag), Arbeit (Board, Freigaben, Abnahmen), Wissen (Wissensbasis, Suche, /ask), Verwaltung (Projekte, Tokens, Konten, Einstellungen, Audit) und Platzhalter stehen gleichrangig nebeneinander. | `app/Sidebar.tsx:33-48` | Hoch |
| F2 | **Drei Platzhalter im Menü:** „Archiv“, „Trends“ und „Neues Incident“ zeigen „Coming soon“. Das wirkt wie ein Prototyp. | `app/router.tsx:22,50,51` | Hoch |
| F3 | **Doppelte Routen:** `/code`, `/ask` und `/ask-code`; `/versionen` und `/versions`; `/neu/feature` und `/items/new`; `/freigaben` und `/workflows/board` zeigen jeweils dieselbe Seite. | `app/router.tsx` | Niedrig |
| F4 | **Uneinheitliche Begriffe und Icons.** „Fragen /ask“ zeigt einen Slash-Befehl im Menü. „Versionen“ hat ein Raketen-Icon. Das Archiv-Icon wird für „Archiv“ und für „Audit-Log“ benutzt. Der Tab „freigabe“ lädt die `ReviewTab`, Review und Gate 1 fallen also sprachlich zusammen. | `Sidebar.tsx`, `router.tsx:32` | Mittel |
| F5 | **Kein geführter Einstieg.** Es fehlt ein „Was ist der nächste Schritt?“ pro Work Item, das über die Stage-Leiste hinausgeht, und ein Onboarding für ein leeres Projekt. | Seitenstruktur | Mittel |
| F6 | **8 Seiten laden noch per `useEffect`/Promise-Kette** statt React Query. `ProjectProvider` schluckt Ladefehler. | `docs/09-…:23-24`, eigene Zählung | Mittel |
| F7 | **Große Seiten ohne Test:** `ProjectsPage` (495 Zeilen), `WorkshopTab`, `OverviewTab`, `LoginPage`, `AskCodePage`; dazu die Komponenten `SubmitDialog`, `SpecHandoff`, `ScenarioDialog`, `CommentThread`, `LiveSpecPanel`, `Conversation`. | `pages/`, `features/` | Mittel |
| F8 | **Barrierefreiheit nur teilweise geprüft.** Offen sind Fokusrückgabe, Kontrast und eine Gesamtprüfung aller Seiten. | `docs/09-…` | Mittel |

### 2.3 Tests

| Bereich | Stand | Lücke |
|---|---|---|
| Backend `approval`, `acceptance`, `persona`, `shared`, `retention`, `access` | je 1 Testklasse | Randfälle: Rollenrechte, doppelte Entscheidungen, falscher Zustand |
| Backend `release`, `review` | 2 Testklassen | Rejection und Wiedereinreichung, Release ohne Abnahme |
| Backend `workshop` | 4 Tests bei 26 Klassen | Streaming, Abbruch, LLM-Timeout |
| Frontend | siehe F7 | Seiten- und Dialogtests |
| E2E | 4 Specs, **alle API-gemockt** | **Kein Full-Stack-Durchlauf** des Hauptablaufs gegen ein echtes Backend mit Testcontainers |

### 2.4 Fehlende Use Cases

1. **Übergabe an Flightdeck/ACTOR** im Format `factory-spec/v1` (B1)
2. **Incident** als zweiter Work-Item-Typ: Route vorhanden, Funktion nicht
3. **Archiv:** abgeschlossene Specs finden und lesen (das Backend `archive` existiert, die Seite fehlt)
4. **Trends/Kennzahlen:** Spec-Qualität über Zeit, Durchlaufzeit pro Gate, KI-Nutzung (Roadmap Phase „Analytics“)
5. **Benachrichtigungen** für Nutzer: In-App-Postfach und E-Mail/Teams. Das Backend erzeugt sie, sichtbar sind sie nur als Zähler.
6. **Spec-Vorlagen** je Projekt oder Domäne
7. **SSO (OIDC)**: in der Roadmap offen
8. **Onboarding:** erstes Projekt, erstes Feature, Beispiel-Spec

---

## 3. Plan

Die Reihenfolge folgt dem Nutzen: zuerst das, was andere Systeme blockiert, dann Klarheit für Nutzer, dann Breite.

### Phase 1 – Übergabe `factory-spec/v1` (Markdown-Export umgesetzt; Zielsystem-Integration offen)

Ziel: Eine freigegebene Spec-Version lässt sich als gemeinsames Markdown-Format `factory-spec/v1` exportieren und von Flightdeck sowie ACTOR importieren.

1. **Umgesetzt:** Markdown-Export `factory-spec/v1` mit SHA-256-Hash, Audit und Strukturprüfung; beide Endpunkte stehen in `docs/08-operations.md`.
2. **Teilweise umgesetzt:** SpecLab bildet die derzeitigen Pontix-/Flightdeck-Prüfregeln lokal nach. Eine gemeinsam nutzbare Validator-Abhängigkeit und stabile Kriterien-IDs über Versionen fehlen.
3. **Teilweise umgesetzt:** Ticket-Plan-Snapshot steht im `## Hintergrund`; Flightdecks Importmodell verwirft diesen Abschnitt. Für strukturierten Import braucht es eine Erweiterung des Zielvertrags.
4. **Offen:** Import in Flightdeck real prüfen und einen ACTOR-Importer samt Empfang/Hash-Verifikation definieren. Siehe `TODO.md`.

### Phase 2 – Workflow aufräumen

1. **Ein Freigabeweg.** Entscheiden, ob Gate 1 über die Workflow-Engine oder über `approval` läuft. Empfehlung: Engine. Danach `gate1-approvals` und `ApprovalCard` entfernen oder die Engine auf `approval` aufsetzen. ADR schreiben.
2. **`Stage` bereinigen.** Für jeden Wert prüfen, ob er erreichbar ist. Ungenutzte Werte (vermutlich `IMPLEMENTATION`, `DEV_TEST`, `STAGING`, `PRODUCTION`) per Migration auf die neuen Werte abbilden und entfernen. Zustandsdiagramm in `docs/02-architecture.md` aufnehmen.
3. **Engine auf Gate 2 und 3 ausdehnen.** Die Engine soll auch auf Abnahme- und Release-Ereignisse hören, damit Vorlagen wie `security-review` den ganzen Ablauf steuern.
4. **Demo-Simulation durch einen echten Release-Nachweis ersetzen.** Das kann ein Jira-Status `Done`, ein Repo-Tag oder eine manuelle Bestätigung mit Link sein. Die Simulation bleibt höchstens als ausdrücklicher Demo-Modus.
5. Überholte Kommentare und den Pfad `scripted` entfernen (B6).

### Phase 3 – Frontend verständlich machen

1. **Navigation gruppieren:**
   - Arbeit: Mein Tag, Board, Freigaben, Abnahmen
   - Wissen: Wissensbasis, Suche, Code fragen
   - Projekt: Versionen, Archiv
   - Verwaltung (nur mit Rechten): Projekte, Tokens, Konten, Einstellungen, Audit

   Einträge nach Rolle ausblenden, wo sie nichts bringen.
2. **Platzhalter raus.** „Archiv“, „Trends“ und „Incident“ aus dem Menü nehmen, bis sie gebaut sind (oder in Phase 5 bauen).
3. **Routen-Aliasse** auf eine Route pro Seite zurückführen und alte Pfade per Redirect weiterleiten.
4. **Begriffe vereinheitlichen.** „Review“ und „Freigabe (Gate 1)“ trennen. Icons eindeutig machen. Slash-Befehle aus Menütexten entfernen. Begriffe in einem Glossar festhalten (`CONTEXT.md`).
5. **„Nächster Schritt“-Karte** im `OverviewTab`: wer etwas tun muss, was zu tun ist, und ein Knopf dorthin.
6. **Usability-Test mit 3 Personen** aus den Rollen RE, PO und QA anhand des Hauptablaufs, dann nachschärfen.
7. Die restlichen 8 `useEffect`-Lader auf React Query umstellen und Ladefehler im `ProjectProvider` anzeigen.
8. Barrierefreiheit vollständig prüfen: axe für alle Routen in Playwright, Fokusrückgabe, Kontrast.

### Phase 4 – Testlücken schließen

1. **Full-Stack-E2E des Hauptablaufs:** Backend mit Testcontainers und `ScriptedLlmGateway`, Frontend gebaut. Ablauf: Feature anlegen → Workshop → Spec → Review → Gate 1 → Abnahme → Release → Export. Läuft in der CI.
2. Backend: Zustands- und Rechtetests für `approval`/Engine, `acceptance`, `release` und `review`, mit Fokus auf falsche Rolle, falschen Zustand und doppelte Entscheidung. Dazu Workshop-Streaming mit Timeout und Abbruch.
3. Frontend: Tests für `ProjectsPage`, `WorkshopTab`, `OverviewTab`, `LoginPage`, `SubmitDialog` und `SpecHandoff`.
4. Optional: k6-Lasttest als manuell auslösbaren CI-Job.

### Phase 5 – Fehlende Use Cases (nach Priorität)

1. **Benachrichtigungen** im Frontend: Postfach mit Ungelesen-Status, danach E-Mail/Teams.
2. **Archiv-Seite** auf Basis des vorhandenen `archive`-Moduls.
3. **Trends/Kennzahlen:** Durchlaufzeit je Gate, Anteil der Einreichungen mit Befunden, KI-Kosten pro Projekt.
4. **Incident** als Work-Item-Typ mit eigenem, kurzem Workflow (`urgent-hotfix`).
5. **Spec-Vorlagen** und **Onboarding** für neue Projekte.
6. **SSO (OIDC)**, sobald ein Kunde danach fragt.
7. **Jira-Live-Prüfung** (B7), sobald Sandbox-Zugangsdaten vorliegen.

---

## 4. Offene Entscheidungen

1. Woher kommen Schema und Validator für `factory-spec/v1`, und in welcher Form (Maven-Abhängigkeit, CLI, Dienst)?
2. Für Gate 1: Workflow-Engine oder Modul `approval` als einziger Weg?
3. Gate 3: Welcher Nachweis zählt als „released“ (Jira, Repo-Tag, manuell)?
4. Sollen Archiv, Trends und Incident gebaut werden oder vorerst ganz aus dem Produkt verschwinden?

## Nachtrag (2026-10-27)

Der Factory-Spec-Export wurde zunächst als JSON umgesetzt und danach anhand der lokalen Pontix- und Flightdeck-Verträge auf das gemeinsame Markdown-Format korrigiert. Diese Markdown-Umstellung braucht vor dem Merge einen frischen Build- und Testlauf.

Damit ist B1 als exportierbare Datei teilweise geschlossen. Offen bleiben die gemeinsame Validator-Verteilung, versionsstabile Kriterien-IDs, Ticket-Plan-Übernahme im Flightdeck-Modell sowie reale Import- und Empfangstests mit Flightdeck und ACTOR. Siehe `TODO.md` und [Export-Design](../specs/2026-10-27-speclab-factory-spec-export-design.md).
