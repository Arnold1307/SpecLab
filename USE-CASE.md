# Anwendungsfälle – SpecLab

SpecLab ist der Arbeitsplatz, an dem Requirements Engineers, POs und BAs eine Spec gemeinsam mit Claude erarbeiten. Die Anwendungsfälle folgen den Personas aus dem System (RE, DEV, QA, PO).

## UC-1: Anforderung in eine Spec überführen

**Akteur:** Requirements Engineer (RE) mit PO.
**Ablauf:** Feature oder Work Item anlegen → KI stellt Rückfragen („Grill“) und deckt Lücken und Widersprüche auf → Spec-Entwurf → Qualitätsampel prüfen.
**Ergebnis:** Spec-Dokument mit Version und Qualitätsbefunden.

## UC-2: Workshop mit dem Fachbereich

**Akteur:** RE moderiert, Fachbereich beteiligt sich.
**Ablauf:** Workshop anlegen → KI-moderierte Fragen → Ergebnisse in die Spec übernehmen.
**Ergebnis:** Nachvollziehbare Entscheidungen im Dokument.

## UC-3: Review und Freigabe (Gate 1)

**Akteur:** Reviewer, PO.
**Ablauf:** Einreichen → Review → Freigabe. Offene Befunde verlangen eine Begründung.
**Ergebnis:** Freigegebene Spec-Version. Die Freigabe läuft über den gewählten Workflow (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`).

## UC-4: Ticket-Plan und Jira-Synchronisation

**Akteur:** PO, DEV.
**Ablauf:** Ticket-Plan aus der freigegebenen Spec erzeugen → Synchronisation nach Jira (bidirektional). Ohne Jira arbeiten die lokalen Fallback-Adapter.
**Ergebnis:** Tickets mit Bezug zur Spec.
**Grenze:** Live-Anbindung an Jira ist noch nicht geprüft.

## UC-5: Übergabepaket exportieren

**Akteur:** PO oder RE.
**Ablauf:** Freigegebene Spec als `factory-spec/v1` exportieren. Der Export trägt Ziel, Nicht-Ziele, nummerierte Akzeptanzkriterien (`AK-n`), Ticket-Plan-Snapshot, SHA-256-Prüfsumme und Audit-Einträge. Optional prüft Pontix den Export.
**Ergebnis:** Markdown-Datei, die ACTOR, Pontix und der Prüfstand lesen.
**Grenze:** Ein Export ohne erreichbaren Validator schlägt fehl, wenn die Pontix-Prüfung aktiv ist (fail closed).

## UC-6: Akzeptanz (Gate 2) und Release (Gate 3)

**Akteur:** PO (Abnahme), Release-Verantwortlicher.
**Ablauf:** Umsetzung abnehmen → Release freigeben.
**Ergebnis:** Abgenommene und veröffentlichte Spec, im Archiv nachvollziehbar.

## UC-7: Spec-Retro

**Akteur:** Team nach Abschluss eines Work Items.
**Ablauf:** Die Retro liest den Verlauf des Work Items und schlägt Wissenseinträge vor. Die Wissensbasis übernimmt sie nur nach Annahme.
**Ergebnis:** Projektwissen mit Quellen.

## UC-8: Audit-Nachweis

**Akteur:** QS oder Auditor.
**Ablauf:** Audit-Log prüfen (Hash-Kette) → exportieren.
**Ergebnis:** Nachweis, dass Änderungen nachträglich nicht unbemerkt verändert wurden.

## Nicht im Umfang

- Direkter Schreibzugriff auf ACTOR oder Flightdeck (der Import liegt bei den Zielsystemen).
- Live-Jira ohne Zugangsdaten im Betrieb.
