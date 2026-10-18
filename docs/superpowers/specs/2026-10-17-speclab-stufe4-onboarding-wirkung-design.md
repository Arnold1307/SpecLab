# SpecLab Stufe 4 — Onboarding, Mehrwert & Wirkungsmessung

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 2

---

## 1. Problem

Selbst wenn SpecLab genehmigt ist, entscheidet sich in der ersten Woche, ob ein Team dabeibleibt:

- **Leerer Start:** Ohne Demo-Profil ist SpecLab nach dem ersten Login leer. Es gibt keinen geführten Weg zum ersten Nutzen.
- **Altbestand bleibt draußen:** Bestehende Tickets, Confluence-Anforderungsseiten oder Word-Lastenhefte lassen sich nicht übernehmen.
- **Generische Fragen:** Die Workshop-Prompts sind domänenneutral. Ein Versicherungs-RE erwartet Fragen zu Tarif, Vertragsstand, Schadenfall, Regulatorik; ein Bank-RE zu Buchungslogik, Fristen, Meldepflichten.
- **Nur Deutsch:** Die Oberfläche ist fest auf Deutsch. Internationale Teams oder Nearshore-Entwickler können nicht mitarbeiten.
- **Barrierefreiheit** ist durch axe-core-Tests abgesichert, aber nicht systematisch auf ein Niveau festgelegt. Öffentliche Auftraggeber verlangen BITV 2.0 / WCAG 2.1 AA.
- **Nutzen nicht belegbar:** Niemand kann zeigen, dass Specs durch SpecLab klarer werden oder schneller freigegeben sind. Ohne Zahl kein Budget für die Ausweitung.

## 2. Ziele

1. **Erster Nutzen in 10 Minuten:** geführter Einstieg vom ersten Login bis zur ersten freigabereifen Spec.
2. **Import** aus Jira/Azure DevOps (offene Tickets in Menge), Confluence-Seiten und Word/PDF-Dokumenten.
3. **Domänen-Vorlagen** für Workshop, Spec-Struktur und Qualitätsprüfung (Start: Versicherung, Bank, öffentliche Verwaltung, interne IT).
4. **Mehrsprachigkeit** Deutsch/Englisch in Oberfläche und KI-Ausgaben, pro Person bzw. Projekt.
5. **Barrierefreiheit** WCAG 2.1 AA als verbindliches Qualitätsziel mit Nachweis.
6. **Wirkungs-Dashboard** auf Team-Ebene mit Vorher-Nachher-Vergleich und exportierbarem Wirkungsbericht.

## 3. Nicht-Ziele

- Gamification mit Punkten oder Ranglisten (widerspricht Leitprinzip 5).
- Eigene Lernplattform. Für Schulung verweist SpecLab auf vorhandene Angebote (z. B. die KI-Micro-Learning-Plattform) und liefert nur kontextnahe Hilfen.

## 4. Konzept

### 4.1 Geführter Einstieg

- **Erster Login als RE:** Assistent mit drei Schritten: Projekt wählen bzw. anlegen → Ticket aus dem verbundenen System wählen (oder Beispiel-Ticket) → Workshop starten. Ziel: nach 10 Minuten eine erste Spec mit Szenarien.
- **Erster Login als Freigebender, QA oder Entwickler:** kurze Rollen-Tour mit genau dem, was diese Rolle tun kann („Hier landen deine Freigaben“, „So kommt die Spec in deinen Coding-Agent“, „So exportierst du Testfälle“).
- **Sandbox-Projekt** pro Person auf Wunsch, mit einem realistischen Beispiel aus der gewählten Domäne. Es ist klar als „Übung“ gekennzeichnet und erscheint in keiner Kennzahl.
- **Kontexthilfe:** kleine „Warum fragt die KI das?“-Erklärungen an Workshop-Fragen (Begründung kommt mit der Frage aus dem Prompt) und Tooltips zu Gates.
- **Leere Zustände** erklären immer den nächsten Schritt. Das setzt das Prinzip „ehrliches Frontend“ aus Stufe 3 fort.

### 4.2 Import

- **Tickets in Menge:** Auswahl per Filter (JQL bzw. WIQL) → Work Items in SpecLab mit Status „unklar“, priorisiert nach einer KI-Einschätzung der Klarheit („Bei diesen 12 Tickets fehlen Akzeptanzkriterien“). Das ist ein starker Einstiegsmoment für POs.
- **Bestehende Anforderungsdokumente:** Upload von Word/PDF oder Confluence-Seite → KI extrahiert Anforderungen und Szenario-Kandidaten als **Entwurf** mit Quellverweis (Seite/Abschnitt) → RE übernimmt, verwirft oder bearbeitet einzeln. Nichts wird ungeprüft zur Spec.
- **Bestehende OpenSpec-Ordner** aus einem Repo einlesen (Gegenrichtung zu Spec 3), damit Teams mit vorhandenen Specs sofort starten.

### 4.3 Domänen-Vorlagen

- Eine **Domänen-Vorlage** bündelt: Glossar-Startpaket (Spec 2), Workshop-Leitfragen, Spec-Abschnitte (z. B. „Regulatorische Auswirkungen“, „Datenschutz-Folgen“), Qualitätsregeln für `SpecQualityService` (z. B. „Jede Anforderung mit Fristen braucht ein Szenario zum Fristablauf“), Standard-Workflow (z. B. `security-review` für alles mit personenbezogenen Daten).
- Vorlagen sind Dateien (JSON/Markdown) wie die Workflow-Vorlagen und können pro Organisation ergänzt werden.
- Start mit **Versicherung** (passend zu IDP und James & Jarvis), danach Bank, öffentliche Verwaltung, interne IT.

### 4.4 Mehrsprachigkeit

- Frontend: Texte in Ressourcendateien (i18n-Bibliothek), Sprache aus Profil oder Browser, Deutsch als Standard.
- Backend-Meldungen (ProblemDetail, Validierung) über Message-Keys mit deutscher und englischer Fassung.
- KI: Projekt-Sprache für Spec-Inhalte; Workshop-Fragen in der Sprache der Person. Die Spec bleibt einsprachig (Projekt-Sprache), eine KI-Übersetzung ist als gekennzeichnete Ansicht möglich.
- Gherkin-Export in Projekt-Sprache (Spec 4).

### 4.5 Barrierefreiheit

- Zielniveau **WCAG 2.1 AA** (BITV 2.0) für alle Kernabläufe: Login, Board, Workshop, Spec-Bearbeitung, Freigabe.
- axe-core bleibt automatisches Netz (Vitest und Playwright). Neu: Tastatur-Durchläufe der Kernabläufe als E2E-Tests und ein manueller Prüfdurchgang mit Screenreader pro Welle.
- Eine Barrierefreiheitserklärung als Vorlage für öffentliche Auftraggeber.

### 4.6 Wirkungs-Dashboard

Kennzahlen pro Projekt und Team, nie pro Person:

| Kennzahl | Quelle | Aussage |
|---|---|---|
| Zeit Ticket → freigegebene Spec | `stage_transition`, `workflow_events` | Wie schnell wird aus einer Idee eine umsetzbare Anforderung? |
| Geklärte Fragen vor Umsetzung | Workshop-Fragen, Entscheidungen | Wie viel Unklarheit wird früh statt spät beseitigt? |
| Rückfragen nach Freigabe | Agent-Rückfragen (Spec 3), neue Spec-Versionen nach Gate 1 | Wie gut war die Spec wirklich? (sinkt im Idealfall) |
| Spec-Qualitätsampel bei Freigabe | `SpecQualityService` | Wird mit Warnungen freigegeben? |
| Freigabe-Liegezeit | `workflow_approvals`, Timeouts | Wo stauen sich Gates? |
| Szenario-Abdeckung im Test | Testfall-Export und Ergebnisse (Spec 4) | Werden Szenarien wirklich getestet? |
| Fehler mit Bezug auf eine Spec | Incident-Tickets, die auf ein Work Item verweisen | Kommen Fehler trotz Spec durch? |
| KI-Kosten pro freigegebener Spec | `llm_call` (Spec 2) | Was kostet die Unterstützung? |

- **Baseline:** Beim Projektstart erfasst SpecLab für importierte Tickets die bisherigen Durchlaufzeiten aus dem Ticketsystem (soweit lesbar). Das Dashboard zeigt dann Vorher und Nachher.
- **Wirkungsbericht** pro Quartal als PDF/Markdown: Kennzahlen, Trend, drei markante Beispiele (z. B. „Im Workshop wurde geklärt, dass der Retry nicht für SEPA gilt — vor der Umsetzung“). Ziel: Ein PO kann damit intern die Fortsetzung begründen.
- **Flow-Metriken im Board** (Ausblick aus dem SDD-Konzept): Durchlaufzeit und WIP je Spalte als kleine Anzeige an der Spalte.
- Anschluss an ein bestehendes DORA-System bleibt lesend, wie im SDD-Konzept beschrieben.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Erste Spec in 10 Minuten
  Angenommen eine Person meldet sich zum ersten Mal als RE an und ihr Projekt ist mit Jira verbunden
  Wenn sie dem geführten Einstieg folgt
  Dann hat sie ohne weitere Hilfe eine Spec mit mindestens einem Szenario im Status "Entwurf"

Szenario: Import mit Klarheits-Einschätzung
  Wenn ein PO 30 offene Tickets per JQL importiert
  Dann zeigt SpecLab sie sortiert nach fehlender Klarheit mit einer kurzen Begründung je Ticket

Szenario: Dokument-Import bleibt Entwurf
  Wenn ein RE ein Lastenheft als PDF hochlädt
  Dann erscheinen extrahierte Anforderungen als Vorschläge mit Seitenangabe
  Und keine davon ist Teil der Spec, bevor der RE sie übernimmt

Szenario: Englische Oberfläche
  Angenommen eine Person hat Englisch als Sprache gewählt
  Wenn sie das Board öffnet
  Dann sind alle Bedienelemente und Fehlermeldungen englisch

Szenario: Keine Personen-Kennzahlen
  Wenn das Wirkungs-Dashboard geöffnet wird
  Dann zeigt es Kennzahlen pro Projekt und Team und bietet keinen Filter auf einzelne Personen
```

## 6. Risiken

- **Dokument-Import erzeugt falsche Sicherheit.** Daher immer Entwurf mit Quellenangabe, nie automatische Übernahme.
- **i18n ist eine Querschnittsarbeit** durch alle Komponenten. Früh anfangen (alle neuen Texte ab Welle 1 schon über Keys), sonst wird es teuer.
- **Wirkungszahlen ohne Baseline** sind wenig wert. Baseline-Erfassung gehört in den Pilot-Start, nicht ans Ende.

## 7. Offene Fragen

- Welche Domäne zuerst (siehe Übersicht, offene Entscheidung 1)?
- Soll der Wirkungsbericht an das Konzept des AI-Enablement-Scanners anschließen (gleiche Kennzahlenlogik für „KI im SDLC“)?
