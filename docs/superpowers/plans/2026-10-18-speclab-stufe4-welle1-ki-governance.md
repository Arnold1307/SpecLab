# Stufe 4 Welle 1 — KI-Governance & LLM-Gateway

Basis: `a8edb12` (Audit/Retention). Branch: `feature/stufe4-welle1-ki-governance`.
Spec: `../specs/2026-10-17-speclab-stufe4-ki-governance-design.md`.

## Umfang

- [ ] Konfigurierbare Anbieter-Registry: bestehendes Anthropic, OpenAI-kompatible Chat-Completions-Endpunkte und ausschließlich im Demo-Profil Scripted. Secrets ausschließlich als Umgebungsreferenz; keine stillen Anbieterwechsel in Produktion.
- [ ] Organisationsvorgaben und strengere Projektrichtlinien: Datenklasse, Anbieter/Modelle, Zweck-Routing, PII-Modus, Funktionen, Kill-Switch, Budget/Warnschwelle, Aufbewahrungsfrist.
- [ ] PII-Prüfung vor Versand (E-Mail, IBAN mit Prüfsumme, Telefon, Steuer-ID mit Prüfsumme, konfigurierbare Fachmuster); stabile Platzhalter pro Aufruf, Wiederherstellung nur in der Nutzerausgabe. Audit speichert ausschließlich maskierte Inhalte bzw. Trefferzahlen.
- [ ] Projektbezogene Aufrufmetadaten, konfigurierbare EUR-Preise je Modell, konservative Kostenreservierung unter PostgreSQL-Zeilensperre, dauerhafte Erfassung unbekannter Kosten und reservierter Beträge bei unklarem Ausgang. Kein hartes Budget ohne Preiskonfiguration.
- [ ] Projektbezogene Retention für neue Aufrufe; historische Aufrufe behalten die bisherige globale Frist.
- [ ] Geschützte Richtlinien-/Nutzungs-API und Projektoberfläche; transparente Anzeige des ausgewählten Anbieters/Modells je Zweck.
- [ ] Unit-/PostgreSQL-/HTTP-Adapter-/Frontend-Tests, vollständige Regression, Build/Lint und Betriebsdokumentation.

## Entscheidungen

Die Registry liegt in der Betriebs-Konfiguration; Projektadministratoren können keine Endpunkte oder Secrets setzen. Ein OpenAI-kompatibler Adapter bedient Unternehmens-Gateways und entsprechend konfigurierte Azure-Endpunkte; native Bedrock-Signierung ist ein separater Adapter. Prompt-Bibliothek, Evaluation und abschnittsweise Herkunftskennzeichnung sind gemäß Gesamt-Spec Welle 2. Die bereits vorhandene Versions-Autorschaft bleibt erhalten.

Budgetreservierungen überdecken zwei mögliche Versuche und die konfigurierte maximale Ausgabe. Bei Timeout/Retry ohne vollständige Nutzungsdaten wird konservativ die Reservierung verrechnet und als Schätzung gekennzeichnet. Abgebrochene Prozesse lassen Reservierungen sichtbar stehen; automatische Freigabe würde mögliche Anbietergebühren verschleiern. Preise sind betreiberseitige Schätzwerte, keine automatisch gepflegte Preisliste.

Technische Grundlage für den kompatiblen Adapter: [Chat Completions API](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create), [Structured Outputs](https://developers.openai.com/api/docs/guides/structured-outputs?api-mode=chat). Live-Anbieteraufrufe sind für die Umsetzung nicht erforderlich; Adaptertests verwenden einen lokalen HTTP-Testserver.
