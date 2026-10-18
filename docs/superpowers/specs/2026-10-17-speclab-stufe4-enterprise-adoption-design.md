# SpecLab Stufe 4 — Enterprise-Adoption (Übersicht)

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Scope:** Was SpecLab braucht, damit (1) ein Unternehmen es einführen *darf* und (2) Menschen es nutzen *wollen*.
**Voraussetzung:** Stufe 3 A–C (Identität, ehrliches Frontend, Betrieb) ist umgesetzt; Phase D (Live-Jira) läuft parallel.

Diese Übersicht ordnet acht Themen-Specs ein. Jede Themen-Spec ist für sich lesbar und bildet die Grundlage für einen eigenen Implementierungsplan (`docs/superpowers/plans/`).

---

## 1. Ausgangslage

SpecLab hat inzwischen einen glaubwürdigen Kern: Workshop mit KI, Spec-Generierung, Review, Workflow-Engine mit Gates, Freigabe/Abnahme/Release, Audit der KI-Aufrufe, echte Anmeldung, saubere Betriebsarten, CI.

Für den Einsatz in einem Konzern oder bei einem Kunden der adesso (Versicherung, Bank, öffentliche Hand) reicht das nicht. Die Gründe liegen fast nie im Kern, sondern an zwei Stellen:

**A) Einführungshürden — „Dürfen wir das?“** (Entscheider: IT-Security, Datenschutz, Betriebsrat, Architektur-Board, Einkauf)
- Eigene Benutzerkonten statt Firmen-Login (SSO) → von IT-Security meist nicht genehmigungsfähig.
- Ein einziger KI-Anbieter, fest verdrahtet, ohne Datenklassifizierung oder Kostenkontrolle → Datenschutz und Einkauf blockieren.
- Keine Mandanten- bzw. Projekttrennung → ein zweites Team kann nicht sinnvoll mitmachen.
- Audit-Nachweise nur in Tabellen, nicht als prüffähiger Bericht → Revision und Regulatorik (BAIT/VAIT, EU-DORA, ISO 27001) haben nichts in der Hand.
- Kein Betriebsmodell für Kubernetes oder Hochverfügbarkeit → der Betrieb nimmt es nicht ab.

**B) Nutzungshürden — „Warum sollte ich das benutzen?“** (Nutzer: RE/BA, PO, Entwickler, QA, Fachbereich)
- SpecLab wirkt wie *noch ein Tool* neben Jira und Confluence statt wie eine Abkürzung darin.
- Der Nutzen endet bei der Freigabe: Entwickler und Coding-Agents bekommen die Spec nicht dort, wo sie arbeiten (Repo, IDE, MCP).
- Freigeben heißt, sich in SpecLab einzuloggen; Benachrichtigungen werden heute nur geloggt (`LoggingNotificationChannel`).
- QA und Fachbereich haben keinen eigenen Nutzen-Moment: keine Testfälle im eigenen Werkzeug, keine verständlichen Release-Notes.
- Der Nutzen ist nicht messbar → niemand kann intern begründen, warum das Team weitermachen sollte.

## 2. Leitprinzipien für Stufe 4

1. **Andocken statt ersetzen.** Jira, Azure DevOps, GitLab/GitHub, Confluence und Teams bleiben führend. SpecLab wird zum besten Ort, um eine Anforderung *klar* zu machen, und schiebt das Ergebnis dorthin, wo gearbeitet wird.
2. **Jede Rolle bekommt in der ersten Woche einen eigenen Nutzen-Moment.** RE: Klarheit vor Entwicklungsstart. Entwickler: Spec und Tasks direkt im Coding-Agent. QA: Testfälle im eigenen Testwerkzeug. PO/Fachbereich: Freigabe aus Teams und verständliche Release-Notes. Management: Wirkung auf Team-Ebene messbar.
3. **Governance ist eingebaut, nicht nachgerüstet.** SSO, Rollen, KI-Richtlinien, Audit und Aufbewahrung sind konfigurierbar, ohne Code zu ändern.
4. **Mensch entscheidet, Agent führt aus.** Die Gates der Workflow-Engine bleiben das Rückgrat. Jede KI-Ausgabe ist als solche gekennzeichnet und nachvollziehbar.
5. **Keine Leistungsüberwachung von Einzelpersonen.** Metriken laufen auf Team- und Projektebene. Das ist im deutschen Umfeld Voraussetzung für die Zustimmung des Betriebsrats.
6. **Die Demo bleibt ein Befehl.** Alles Neue muss im Profil `demo` ohne externe Systeme vorführbar bleiben (Anti-Ziel aus Stufe 3 gilt weiter).

## 3. Themenkarte

| # | Themen-Spec | Hebel | Hürde |
|---|---|---|---|
| 1 | [SSO, Projekte & Rollen](./2026-10-17-speclab-stufe4-sso-projekte-rollen-design.md) | Firmen-Login, Projekttrennung, Rechte pro Projekt, API-Tokens | A |
| 2 | [KI-Governance & LLM-Gateway](./2026-10-17-speclab-stufe4-ki-governance-design.md) | Anbieterwahl (inkl. Azure OpenAI, Bedrock, On-Prem), Datenklassen, PII-Schutz, Budgets, Prompt-Bibliothek | A |
| 3 | [Agent-Handoff: OpenSpec-Repo & MCP](./2026-10-17-speclab-stufe4-agent-handoff-design.md) | Spec als Merge Request ins Repo, MCP-Server für Coding-Agents, Rückmeldung von Tasks und MRs | B |
| 4 | [Integrationen & Benachrichtigungen](./2026-10-17-speclab-stufe4-integrationen-design.md) | Azure DevOps, Confluence, Teams/Slack/Mail, Xray/Zephyr, Deep Links aus Jira | B |
| 5 | [Zusammenarbeit & Freigaben](./2026-10-17-speclab-stufe4-zusammenarbeit-freigaben-design.md) | @Mentions, Freigabe aus Teams/Mail, Vertretung, Fachbereichs-Ansicht, Release-Notes | B |
| 6 | [Audit, Nachvollziehbarkeit & Compliance](./2026-10-17-speclab-stufe4-audit-compliance-design.md) | Fälschungssicheres Audit-Log, Trace-Bericht Ticket→Release, Lösch- und Aufbewahrungskonzept | A |
| 7 | [Onboarding, Mehrwert & Wirkungsmessung](./2026-10-17-speclab-stufe4-onboarding-wirkung-design.md) | Erste 10 Minuten, Import, Domänen-Vorlagen, DE/EN, Barrierefreiheit, Wirkungs-Dashboard | B |
| 8 | [Betrieb & Skalierung im Unternehmen](./2026-10-17-speclab-stufe4-betrieb-skalierung-design.md) | Helm/Kubernetes, Hochverfügbarkeit, OpenTelemetry, Air-Gap, SBOM, Upgrades | A |

## 4. Reihenfolge (Wellen)

Die Reihenfolge folgt dem Weg eines Pilotkunden: erst *genehmigungsfähig*, dann *begeisternd*, dann *skalierbar*.

**Welle 1 — Pilotfähig (ein Team bei einem Kunden)**
- 1 SSO (OIDC) + Projekte + Projektrollen — ohne SSO keine Freigabe durch IT-Security.
- 2 KI-Governance: Anbieter-Abstraktion, Datenklasse pro Projekt, Audit-Aufbewahrung — ohne das keine Zustimmung vom Datenschutz.
- 3 Agent-Handoff: OpenSpec-Export als Merge Request + MCP-Server (nur lesend) — der stärkste „Wow“-Moment für Entwickler.
- 4 (Teil) Mail- und Teams-Benachrichtigungen statt Logging.

**Welle 2 — Begeisternd (mehrere Teams, Fachbereich eingebunden)**
- 5 Freigabe aus Teams/Mail, Vertretung, Fachbereichs-Ansicht, Release-Notes.
- 4 Azure DevOps, Confluence-Publikation, Xray/Zephyr-Export.
- 7 Onboarding, Import, Domänen-Vorlagen, Wirkungs-Dashboard.
- 3 MCP schreibend (Task-Status, Rückfragen vom Agent an den RE).

**Welle 3 — Skalierbar (Plattform für die Organisation)**
- 6 Fälschungssicheres Audit-Log, Trace-Bericht, Aufbewahrungsregeln.
- 8 Helm/Kubernetes, Hochverfügbarkeit, Observability, Air-Gap.
- 1 SCIM-Provisionierung, projektübergreifende Suche und Wiederverwendung.

## 5. Wie wir Erfolg messen

| Ziel | Messgröße | Zielwert Pilot (3 Monate) |
|---|---|---|
| Genehmigungsfähigkeit | Security-/Datenschutz-Freigabe beim Pilotkunden erteilt | ja, ohne Ausnahmegenehmigung |
| Aktivierung | Anteil eingeladener Nutzer, die in Woche 1 eine Spec bearbeiten oder freigeben | ≥ 60 % |
| Bindung | Teams, die nach 8 Wochen noch ≥ 70 % ihrer neuen Stories über SpecLab klären | ≥ 1 von 2 Pilotteams |
| Klarheit vor Entwicklung | Offene Fragen, die im Workshop statt in der Umsetzung geklärt werden | messbar steigend (Baseline in Woche 1) |
| Durchlauf | Zeit vom Ticket bis zur freigegebenen Spec | sinkt gegenüber Baseline |
| Entwicklernutzen | Anteil freigegebener Specs, die per MR/MCP beim Coding-Agent landen | ≥ 50 % |

Die Messgrößen entstehen aus Spec 7 (Wirkungs-Dashboard) und laufen ausschließlich auf Team-Ebene.

## 6. Nicht-Ziele von Stufe 4

- SpecLab wird kein Ersatz für Jira/Azure Boards (kein eigenes Backlog-Management, keine Sprintplanung).
- Kein eigenes Coding-Agent-Produkt: SpecLab liefert Kontext an bestehende Agents (Claude Code, Antigravity, Copilot) und bekommt Status zurück.
- Kein Mandantenbetrieb mehrerer Firmen in einer Instanz (SaaS-Multi-Tenancy). Eine Instanz = eine Organisation mit vielen Projekten.
- Keine Bewertung oder Rangliste einzelner Personen.

## 7. Abhängigkeiten und Querschnitt

- **Phase D (Live-Jira)** ist Grundlage für Spec 4 (Azure DevOps nutzt dieselbe `TicketSystem`-Naht) und Spec 6 (Trace-Bericht braucht echte Ticket-IDs).
- **Projekte (Spec 1)** sind Querschnitt: KI-Richtlinien (2), Repo-Ziel (3), Integrationen (4), Aufbewahrung (6) und Metriken (7) hängen am Projekt. Spec 1 kommt daher zuerst.
- **Benachrichtigungs-Port** (`NotificationChannel`) existiert bereits und wird in Spec 4 mit echten Adaptern gefüllt. Spec 5 baut darauf auf.
- **`AuditingLlmGateway` / `llm_call`** sind die Basis für Spec 2 (Kosten, Aufbewahrung) und Spec 6 (Nachweis).
- **`OpenSpecRenderer`** erzeugt heute schon `proposal.md`, `design.md`, `tasks.md` und `specs/`. Spec 3 macht daraus einen echten Merge Request.

## 8. Offene Entscheidungen für den Owner

1. **Zielmarkt des ersten Piloten:** Versicherung (passt zu IDP / James & Jarvis) oder ein interner adesso-Bereich? Davon hängen Domänen-Vorlagen (Spec 7) und Compliance-Schwerpunkt (Spec 6, BAIT/VAIT vs. ISO 27001) ab.
2. **Standard-Identitätsanbieter:** Microsoft Entra ID (wahrscheinlichster Fall bei Kunden) oder Keycloak (eigene Infrastruktur)? Beide gehen über OIDC; die Entscheidung betrifft Gruppen-Mapping und Test-Setup.
3. **KI-Anbieter im Pilot:** Anthropic direkt, Azure OpenAI (EU-Region) oder ein vorhandenes Unternehmens-Gateway (z. B. LiteLLM)? Spec 2 unterstützt alle, aber einer muss zuerst gebaut und getestet werden.
4. **Ziel-Repo-Plattform für Spec 3:** GitLab (adesso-intern üblich) oder GitHub zuerst?
5. **Sprache der Oberfläche:** heute Deutsch fest verdrahtet. Englisch als zweite Sprache in Welle 2 (Spec 7) oder früher?
