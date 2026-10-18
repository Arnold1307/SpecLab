# SpecLab Stufe 4 — Integrationen & Benachrichtigungen

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 1 (Mail, Teams), Welle 2 (Azure DevOps, Confluence, Xray/Zephyr, Deep Links)

---

## 1. Problem

- **Benachrichtigungen kommen nicht an:** `NotificationChannel` ist ein Port mit nur einem Adapter, `LoggingNotificationChannel` („nothing is actually delivered“). Freigaben, Timeouts und Eskalationen der Workflow-Engine bleiben unbemerkt, wenn niemand aktiv in SpecLab schaut.
- **Nur Jira:** Phase D bringt Live-Jira. Viele Konzerne (gerade Microsoft-lastige Versicherungen und Banken) arbeiten mit **Azure DevOps Boards**.
- **Wissen bleibt in SpecLab:** Freigegebene Specs und Release-Notes erreichen Confluence bzw. das Wiki nicht, wo Fachbereich und Betrieb lesen.
- **QA hat keinen Anschluss:** Die Szenarien sind Testfälle in Wartestellung, aber es gibt keinen Weg in Xray, Zephyr oder Azure Test Plans.
- **Kein Einstieg aus dem gewohnten Tool:** Wer in Jira ein Ticket öffnet, sieht nicht, dass es dazu eine Spec in SpecLab gibt.

## 2. Ziele

1. Echte Benachrichtigungen über **E-Mail**, **Microsoft Teams** und **Slack**, mit Einstellungen pro Person.
2. **Azure DevOps Boards** als zweites Ticketsystem hinter derselben `TicketSystem`-Naht wie Jira.
3. **Confluence-Publikation** freigegebener Specs und Release-Notes (einseitig, SpecLab → Confluence).
4. **Testfall-Export** der Szenarien nach Xray, Zephyr Scale und Azure Test Plans sowie als `.feature`-Dateien.
5. **Deep Links und Einblendung** in Jira bzw. Azure DevOps: „Spec in SpecLab öffnen“ mit Status.
6. Einheitliche **Integrationsübersicht** pro Projekt mit Gesundheitsstatus.

## 3. Nicht-Ziele

- Zwei-Wege-Synchronisation von Confluence-Seiten.
- Eigene Chat-Funktion.
- Vollwertige Marketplace-Apps im ersten Schritt (ein Jira-Forge-Panel ist als spätere Option beschrieben).

## 4. Konzept

### 4.1 Benachrichtigungen

- Adapter für den bestehenden Port `NotificationChannel`:
  - `MailNotificationChannel` (SMTP, Spring Mail), HTML-Vorlage + Textversion, Absender konfigurierbar.
  - `TeamsNotificationChannel` über **Microsoft Graph** (Chat-Nachricht an die Person bzw. Beitrag im Team-Kanal des Projekts) mit **Adaptive Cards**. Fallback: Workflows-Webhook (Power Automate) pro Kanal für Kunden ohne Graph-Freigabe.
  - `SlackNotificationChannel` (Bot-Token, Block Kit).
- **Ereignisse:** Freigabe angefordert, Freigabe erteilt/abgelehnt, Erinnerung 75 % und Eskalation 100 % (bestehender `WorkflowTimeoutJob`), @Mention (Spec 5), Rückfrage eines Agents (Spec 3), Budget-Warnung (Spec 2), Integrationsfehler.
- **Einstellungen pro Person:** Kanal je Ereignistyp, Sammel-Mail (täglich), Ruhezeiten. Standard: Mail für Freigaben, alles andere in der Inbox.
- **Zustellung** über eine Outbox-Tabelle mit Retry und Status, damit Ausfälle sichtbar werden statt still zu verschwinden. Spring Modulith Event Publication Registry ist das Vorbild.
- Die Freigabe direkt aus Teams oder Mail beschreibt [Zusammenarbeit & Freigaben](./2026-10-17-speclab-stufe4-zusammenarbeit-freigaben-design.md).

### 4.2 Azure DevOps Boards

- `AzureDevOpsTicketAdapter` für `TicketSystem`: Work Items lesen (WIQL-Abfrage für „offen, ohne Spec“), Status setzen, Kommentare mit Link, Felder lesen (Titel, Beschreibung, Akzeptanzkriterien).
- Authentifizierung per Service Principal (Entra ID) oder PAT als Übergang.
- **Status-Mapping** pro Projekt wie in Phase D: Workflow-Stage ↔ Zustand des Prozesses (Agile, Scrum, CMMI oder ein eigener geerbter Prozess).
- Gleiche Richtlinie wie bei Jira: nur verknüpfte Work Items werden synchronisiert, eingehende Statuswechsel sind nur vorwärts erlaubt, sonst wird eine sichtbare Abweichung angezeigt.

### 4.3 Confluence

- Pro Projekt: Bereich (Space) und Elternseite.
- Bei Freigabe bzw. Release wird eine Seite angelegt oder aktualisiert: Zusammenfassung, Anforderungen, Szenarien, Entscheidungen, Freigabeprotokoll, KI-Kennzeichnung, Link zurück.
- Seiten tragen den Hinweis „Gepflegt durch SpecLab — Änderungen bitte dort“. Manuelle Änderungen in Confluence werden beim nächsten Update erkannt (Versionsvergleich) und nicht überschrieben, sondern als Konflikt gemeldet.
- Confluence Cloud (REST v2) und Data Center (REST v1) über zwei Adapter derselben `CodeWiki`-Naht.

### 4.4 Testfall-Export

- **Gherkin-Datei** pro Capability (`.feature`, deutsche Schlüsselwörter `Funktionalität`, `Szenario`, `Angenommen`, `Wenn`, `Dann` oder Englisch, je Projekt einstellbar).
- **Xray** (Jira): Testfälle vom Typ „Cucumber“ mit Verknüpfung zur Story, gruppiert in einem Test-Set pro Spec-Version.
- **Zephyr Scale**: Testfälle mit BDD-Skript und Verknüpfung zur Story.
- **Azure Test Plans**: Testfälle in einer Suite pro Work Item.
- Export ist **idempotent**: Erneuter Export aktualisiert bestehende Testfälle über eine gespeicherte Zuordnung `scenario_id ↔ externer Testfall`.
- Rückkanal (Welle 3): Testergebnisse lesen und an Szenarien anzeigen („3/4 bestanden in Staging“). Das bedient das Versions-Dashboard aus dem SDD-Konzept.

### 4.5 Deep Links und Einblendung

- Kommentar bzw. Weblink im Ticket beim Verknüpfen: „Spec in SpecLab: <Link> — Status: In Freigabe (2/3)“. Der Kommentar wird bei Statuswechsel aktualisiert, nicht neu geschrieben.
- **Später (optional):** Jira-Forge-App bzw. Azure-DevOps-Extension mit einem Panel, das Spec-Status, offene Fragen und Freigaben zeigt. Bewusst nach Welle 2, weil Marketplace-Freigaben beim Kunden Zeit kosten.

### 4.6 Integrationsübersicht

- Seite „Integrationen“ pro Projekt: Ticketsystem, Repo (Spec 3), Wiki, Testwerkzeug, Benachrichtigungskanäle.
- Je Integration: verbunden ja/nein, letzter erfolgreicher Abgleich (echte Zeit, keine Platzhalter), letzte Fehler mit Klartext, Button „Verbindung testen“.
- Fehler erscheinen zusätzlich im Board als Hinweis und an Admins als Benachrichtigung. Leitsatz aus Stufe 3: kein stilles Scheitern.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Freigabe-Anfrage per Mail
  Angenommen Paul hat für "Freigabe angefordert" den Kanal Mail gewählt
  Wenn PROJ-347 die Stage "approval" erreicht und Paul freigeben darf
  Dann erhält Paul eine Mail mit Zusammenfassung, Link und Frist
  Und die Zustellung steht mit Status "gesendet" in der Outbox

Szenario: Teams nicht erreichbar
  Angenommen Microsoft Graph antwortet mit 503
  Wenn eine Benachrichtigung zugestellt werden soll
  Dann wird sie bis zu fünfmal mit wachsendem Abstand wiederholt
  Und danach erscheint sie als "fehlgeschlagen" in der Integrationsübersicht

Szenario: Azure DevOps als Ticketsystem
  Angenommen Projekt VERTRAG ist mit Azure DevOps verbunden
  Wenn der RE "Neues Feature" öffnet
  Dann sieht er offene Work Items aus Azure DevOps ohne verknüpfte Spec

Szenario: Szenarien nach Xray
  Angenommen die Spec von PROJ-347 hat 6 Szenarien
  Wenn QA "Nach Xray exportieren" wählt
  Dann existieren 6 Cucumber-Testfälle, verknüpft mit PROJ-347
  Und ein erneuter Export nach einer Änderung aktualisiert sie, statt neue anzulegen

Szenario: Confluence-Seite nicht überschreiben
  Angenommen jemand hat die von SpecLab gepflegte Seite in Confluence bearbeitet
  Wenn eine neue Spec-Version freigegeben wird
  Dann meldet SpecLab einen Konflikt und überschreibt die Seite nicht
```

## 6. Risiken

- **Microsoft Graph braucht Admin-Consent** beim Kunden; das dauert. Darum der Webhook-Fallback und Mail als Standard.
- **Xray und Zephyr ändern ihre APIs häufig.** Adapter klein halten, Gherkin-Datei als immer funktionierender Weg.
- **Viele Adapter = viel Testaufwand.** Pro Adapter Vertragstests gegen aufgezeichnete Antworten (WireMock) plus ein manueller Abnahmelauf gegen eine Sandbox.

## 7. Offene Fragen

- Welche Kombination hat der Pilotkunde (Jira + Confluence + Xray oder Azure DevOps + Teams)? Das bestimmt die Reihenfolge innerhalb von Welle 2.
- Sollen Release-Notes (Spec 5) automatisch in Confluence und als Teams-Beitrag erscheinen?
