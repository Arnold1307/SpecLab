# SpecLab Stufe 4 — Audit, Nachvollziehbarkeit & Compliance

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 3 (Grundlagen wie Aufbewahrung von KI-Daten schon in Welle 1 über Spec 2)

> Hinweis: Diese Spec beschreibt technische Funktionen, die Nachweispflichten unterstützen. Sie ersetzt keine rechtliche Bewertung. Welche Anforderungen konkret gelten, klären Datenschutz, Compliance und Revision des jeweiligen Kunden.

---

## 1. Problem

SpecLab sammelt schon viele Nachweise: `workflow_events` (unveränderliche Workflow-Historie), `llm_call` (jeder KI-Aufruf), `stage_transition`, `changelog`, Freigaben mit Person und Zeit. Für Revision und Regulatorik reicht das nicht, weil:

- **Unveränderlichkeit ist nur eine Konvention.** Wer Datenbankzugriff hat, kann Einträge ändern, ohne dass es auffällt.
- **Es gibt keinen Bericht.** Prüfer wollen pro Änderung eine Kette sehen: Anforderung → Spec-Version → Freigabe → Umsetzung → Test → Release. Heute müsste man dafür SQL schreiben.
- **Kein Lösch- und Aufbewahrungskonzept.** Personenbezogene Daten (Namen in Kommentaren, Inhalte in Prompts) werden unbegrenzt gespeichert; Löschanfragen nach DSGVO lassen sich nicht sauber bedienen.
- **Nutzeraktionen außerhalb der Workflows** (Anmeldung, Kontoänderungen, Richtlinienänderungen, Exporte) werden nicht zentral protokolliert.
- **Mitbestimmung:** Ohne klare Regeln, welche Auswertungen über Personen möglich sind, ist eine Einführung in Deutschland mit Betriebsrat schwierig.

Regulierte Kunden (Versicherungen und Banken: VAIT/BAIT, EU-DORA zur digitalen operationalen Resilienz; allgemein ISO 27001, ISO 9001; bei KI-Einsatz die Transparenzpflichten des EU AI Act) brauchen genau diese Nachweise.

## 2. Ziele

1. **Fälschungserkennbares Audit-Log** für alle sicherheits- und freigaberelevanten Ereignisse.
2. **Trace-Bericht** pro Work Item, Release und Zeitraum als PDF und maschinenlesbar (JSON/CSV).
3. **Aufbewahrungs- und Löschregeln** pro Datenart und Projekt, inklusive Pseudonymisierung ausgeschiedener Personen.
4. **Zentrale Protokollierung** von Admin- und Sicherheitsereignissen, exportierbar an ein SIEM.
5. **Mitbestimmungsfreundliches Auswertungsmodell**, dokumentiert als Vorlage für eine Betriebsvereinbarung.

## 3. Nicht-Ziele

- SpecLab wird kein GRC-Werkzeug (Risikoregister, Kontrollkataloge).
- Keine qualifizierte elektronische Signatur für Freigaben (kann über einen externen Signaturdienst später ergänzt werden).

## 4. Konzept

### 4.1 Audit-Log

- Neue Tabelle `audit_log` (nur `INSERT`, Datenbankrolle der Anwendung ohne `UPDATE`/`DELETE`-Recht auf diese Tabelle):
  `seq`, `at`, `actor_account_id`, `actor_kind` (`USER`, `TOKEN`, `SYSTEM`, `INTEGRATION`), `project_id`, `action`, `target_type`, `target_id`, `details` (JSON, ohne Inhalte personenbezogener Freitexte), `prev_hash`, `hash`.
- **Hash-Kette:** `hash = SHA-256(prev_hash || kanonisches JSON des Eintrags)`. Eine Prüffunktion (Admin-UI und Kommandozeile) verifiziert die Kette und zeigt die erste Bruchstelle.
- **Verankerung:** Täglich wird der aktuelle Kopf-Hash extern abgelegt (z. B. Objektspeicher mit Write-Once/Object-Lock, oder signiert per Mail an ein Archivpostfach). Damit fällt auch das Neuschreiben der ganzen Kette auf.
- **Quellen:** Anmeldung/Abmeldung/Fehlversuche, Konto- und Rollenänderungen, Projekt- und Richtlinienänderungen, Freigaben und Ablehnungen (gespiegelt aus `workflow_events`), Spec-Versionen, Exporte, MCP-Zugriffe (Spec 3), Löschläufe (4.3).
- **SIEM-Export:** Ereignisse zusätzlich als strukturierte Logzeilen (JSON, Syslog-fähig), damit Splunk, Sentinel oder ELK sie aufnehmen können.

### 4.2 Trace-Bericht

- **Kette pro Work Item:** Ticket (mit externer ID) → Workshop-Entscheidungen → Spec-Versionen mit Diff → Freigaben (wer, wann, Kanal, Vertretung) → Repo-Handoff und MRs (Spec 3) → Testfälle und Ergebnisse (Spec 4) → Release und Umgebung → Archiv.
- **KI-Anteil:** pro Spec-Version Anteil KI-erzeugter und KI-bearbeiteter Passagen, verwendete Modelle und Prompt-Versionen (Spec 2).
- **Formate:** PDF (für Prüfer), JSON (für Werkzeuge), CSV-Übersicht pro Zeitraum („alle Releases im Q3 mit Freigabenachweis“).
- **Lücken werden sichtbar,** nicht geglättet: z. B. „Release ohne verknüpfte Testergebnisse“ oder „Freigabe nach Fristablauf eskaliert“.
- Jeder Bericht trägt den Audit-Kopf-Hash zum Erzeugungszeitpunkt, damit er später gegen das Log geprüft werden kann.

### 4.3 Aufbewahrung und Löschung

| Datenart | Standard | Konfigurierbar | Hinweis |
|---|---|---|---|
| Specs, Entscheidungen, Freigaben | unbegrenzt bzw. nach Archivfrist des Projekts | ja | Nachweis-Charakter |
| Prompt- und Antworttexte in `llm_call` | 90 Tage | ja (Spec 2) | Metadaten (Modell, Tokens, Kosten, Prompt-Version) bleiben |
| Kommentare | wie Specs | ja | Löschung einzelner Kommentare durch Autor, im Audit vermerkt |
| Benachrichtigungs-Outbox | 30 Tage | ja | |
| Sessions | Ablauf nach Timeout | nein | |
| Audit-Log | 10 Jahre | ja (nur verlängern) | keine Freitexte, nur IDs |

- Ein nächtlicher `RetentionJob` löscht bzw. leert Felder nach Regel und schreibt einen Audit-Eintrag mit Anzahl.
- **Ausgeschiedene Personen:** Konto deaktivieren (SSO/SCIM) → nach konfigurierbarer Frist Pseudonymisierung der Persona („Ehemalige Person #A7F2“). Freigaben bleiben als Nachweis erhalten, sind aber nicht mehr direkt einer Person zuordenbar. Die Zuordnungstabelle liegt getrennt und ist nur für berechtigte Prüfungen zugänglich.
- **Auskunft nach Art. 15 DSGVO:** Export aller Daten zu einer Person (Konto, Kommentare, Freigaben, Prompts mit ihren Eingaben) als ZIP für den Datenschutz.

### 4.4 Mitbestimmungsfreundliche Auswertung

- Alle Kennzahlen (Spec 7) laufen auf **Team- bzw. Projektebene**. Die Oberfläche bietet keine Rangliste und keine Auswertung „pro Person über Zeit“.
- Personenbezug gibt es nur dort, wo er fachlich nötig ist (wer hat freigegeben) und im Audit-Log, dessen Einsicht auf eine Rolle `AUDITOR` beschränkt ist und selbst protokolliert wird.
- Mitgeliefert wird eine **Dokumentation für Betriebsrat und Datenschutz**: Zweck, Datenarten, Auswertungen, Zugriffsrollen, Aufbewahrung. Sie dient als Grundlage für eine Betriebsvereinbarung bzw. das Verzeichnis von Verarbeitungstätigkeiten.

### 4.5 Rolle `AUDITOR`

- Neue Organisationsrolle: liest alle Projekte nur lesend, darf Trace-Berichte erzeugen und das Audit-Log prüfen, kann nichts ändern und nichts freigeben.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Manipulation wird erkannt
  Angenommen im Audit-Log wurde direkt in der Datenbank ein Eintrag geändert
  Wenn ein Auditor "Kette prüfen" ausführt
  Dann meldet SpecLab die erste ungültige Sequenznummer

Szenario: Trace-Bericht eines Releases
  Angenommen Release v4.3.0 enthält 6 Work Items
  Wenn ein Auditor den Trace-Bericht als PDF erzeugt
  Dann enthält er pro Work Item Spec-Version, Freigaben mit Person und Zeit, MR, Testergebnis und Umgebung
  Und Lücken sind als solche markiert

Szenario: Prompt-Aufbewahrung
  Angenommen retention_days_prompts ist 90
  Wenn der RetentionJob läuft
  Dann sind Prompt- und Antworttexte älterer llm_call-Einträge geleert, Metadaten bleiben
  Und ein Audit-Eintrag nennt die Anzahl

Szenario: Pseudonymisierung
  Angenommen Paul ist seit mehr als der eingestellten Frist deaktiviert
  Wenn der RetentionJob läuft
  Dann zeigen alte Freigaben "Ehemalige Person #…" statt Pauls Namen
  Und die Prüfkette des Audit-Logs bleibt gültig

Szenario: Keine Personen-Rangliste
  Wenn ein Projekt-Admin das Wirkungs-Dashboard öffnet
  Dann gibt es keine Auswertung, die Kennzahlen einzelnen Personen zuordnet
```

## 6. Risiken

- **Pseudonymisierung gegen Hash-Kette:** Das Audit-Log enthält nur IDs und keine Namen, daher bleibt die Kette gültig. Freitexte dürfen nie ins Audit-Log; das wird per Test geprüft.
- **PDF-Erzeugung** ist ein eigener Baustein (z. B. OpenPDF oder HTML→PDF); Layout mit Revision abstimmen.
- **Rechtliche Einordnung** ist kundenspezifisch. Die Spec liefert Bausteine, nicht die Bewertung.

## 7. Offene Fragen

- Welche Prüfstandards stehen beim Pilotkunden im Vordergrund (VAIT/EU-DORA bei Versicherung, ISO 27001 intern)?
- Wo soll der tägliche Kopf-Hash verankert werden (Objektspeicher mit Object Lock, Archivpostfach, internes Ticket)?
