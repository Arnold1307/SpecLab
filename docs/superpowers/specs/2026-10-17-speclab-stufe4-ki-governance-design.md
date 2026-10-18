# SpecLab Stufe 4 — KI-Governance & LLM-Gateway

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 1 (Anbieter, Datenklasse, Aufbewahrung), Welle 2 (Prompt-Bibliothek, Evaluation)

---

## 1. Problem

- **Ein Anbieter, fest verdrahtet:** Spring AI mit `spring-ai-starter-model-anthropic`, Modell in `application.yml`. Viele Unternehmen dürfen nur über einen freigegebenen Weg an Modelle: Azure OpenAI in der EU, AWS Bedrock, ein internes Gateway (z. B. LiteLLM) oder ein On-Prem-Modell.
- **Keine Datenklassen:** Ein Projekt mit Kundendaten (Versicherungsfälle, Gesundheitsdaten) und ein internes Tool-Projekt laufen über denselben Kanal.
- **Keine Kostenkontrolle:** `llm_call` protokolliert Aufrufe, aber es gibt keine Budgets, keine Auswertung pro Projekt und keine Grenze.
- **Prompts im Code:** `prompts/*.md` liegen im Classpath. Fachliche Anpassungen (Branchenbegriffe, Hausstandard für Szenarien) brauchen ein Release.
- **Kennzeichnung:** Was die KI geschrieben hat und was ein Mensch, ist an der Spec nicht dauerhaft sichtbar. Das ist für Vertrauen, Revision und die Transparenzpflichten des EU AI Act relevant.

## 2. Ziele

1. Mehrere **Anbieter** konfigurierbar; **Routing nach Zweck** (`LlmPurpose`) und Projekt.
2. **KI-Richtlinie pro Projekt:** erlaubte Anbieter und Modelle, Datenklasse, PII-Behandlung, Budget, Aufbewahrung.
3. **PII-Schutz** vor dem Versand: erkennen, maskieren oder blockieren.
4. **Kosten und Budgets** pro Projekt sichtbar, mit Warnschwelle und hartem Limit.
5. **Prompt-Bibliothek** mit Versionen, pro Organisation und Projekt überschreibbar, mit Freigabe.
6. **Herkunftskennzeichnung** jeder KI-erzeugten Passage bis in den Export.
7. **Not-Aus:** KI pro Projekt oder global sofort abschaltbar, SpecLab bleibt manuell bedienbar.

## 3. Nicht-Ziele

- Eigenes Modell-Training oder Fine-Tuning.
- Ein vollwertiges KI-Gateway-Produkt. SpecLab hat eine schlanke eigene Schicht und kann sich *hinter* ein Unternehmens-Gateway hängen.

## 4. Konzept

### 4.1 Anbieter und Routing

- `LlmGateway` bleibt der Port. Neue Adapter neben `AnthropicLlmGateway`:
  - `OpenAiCompatibleLlmGateway` — deckt Azure OpenAI, LiteLLM, vLLM, Ollama und die meisten Unternehmens-Gateways ab.
  - `BedrockLlmGateway` — für AWS-Kunden (Claude über Bedrock in einer EU-Region).
- **Anbieter-Registry** (Konfiguration oder Admin-UI): `id`, `type`, `base_url`, `region`, `secret_ref` (nur Verweis auf Umgebungsvariable/Secret, nie der Schlüssel selbst), `data_classes_allowed`.
- **Routing:** `(project.ai_policy, LlmPurpose) → provider + model`. Beispiel: Workshop-Fragen auf ein schnelles Modell, Spec-Generierung auf ein starkes Modell.
- `AuditingLlmGateway` bleibt die äußere Schale (Timeout, Retry, Audit) und bekommt die Richtlinienprüfung davor.
- `AiStatus` zeigt pro Projekt den tatsächlich gerouteten Anbieter und das Modell an (Transparenz im UI).

### 4.2 KI-Richtlinie (`ai_policy`)

| Feld | Bedeutung |
|---|---|
| `data_class` | `PUBLIC`, `INTERNAL`, `CONFIDENTIAL`, `STRICTLY_CONFIDENTIAL` |
| `providers_allowed` | Liste aus der Registry; ein Anbieter ist nur nutzbar, wenn er die Datenklasse erlaubt |
| `pii_mode` | `OFF`, `MASK`, `BLOCK` |
| `budget_month_eur`, `warn_at_percent` | Monatsbudget und Warnschwelle |
| `retention_days_prompts` | Wie lange Prompt- und Antworttexte in `llm_call` gespeichert werden (Metadaten bleiben, siehe Spec 6) |
| `features_enabled` | z. B. Workshop, Spec-Generierung, Ask-the-Code, Release-Notes einzeln abschaltbar |
| `kill_switch` | sofortiges Abschalten aller KI-Funktionen des Projekts |

Es gibt eine Organisations-Vorgabe; Projekte dürfen nur **strenger** sein.

### 4.3 PII-Schutz

- Vor jedem Aufruf läuft ein `PiiGuard` über Prompt und Kontext.
- Erste Stufe: Muster und Prüfsummen für typische deutsche Merkmale (IBAN, E-Mail, Telefonnummer, Versicherungs- und Vertragsnummern per konfigurierbarem Regex, Steuer-ID, Kfz-Kennzeichen).
- Zweite Stufe (optional): NER-Modell lokal (z. B. Presidio) für Personennamen und Adressen.
- `MASK` ersetzt durch stabile Platzhalter (`<PERSON_1>`) und setzt sie in der Antwort zurück. `BLOCK` bricht ab und zeigt dem Nutzer, was gefunden wurde.
- Treffer werden im Audit gezählt, nicht im Klartext gespeichert.

### 4.4 Kosten

- `llm_call` bekommt `project_id`, `provider`, `model`, `input_tokens`, `output_tokens`, `cost_eur` (aus einer Preistabelle pro Modell).
- Projekt-Dashboard: Kosten pro Monat, pro Zweck, pro Spec. Bei Erreichen der Warnschwelle Benachrichtigung an den Projekt-Admin (Spec 4). Beim harten Limit liefern KI-Funktionen eine klare Meldung; manuelle Arbeit geht weiter.

### 4.5 Prompt-Bibliothek

- Prompts wandern aus `prompts/*.md` in eine versionierte Tabelle `prompt_template` (`key`, `scope` ORG/PROJECT, `version`, `body`, `status` DRAFT/ACTIVE, `approved_by`). Die Dateien bleiben als mitgelieferte Standardversion.
- Änderungen an aktiven Prompts gehen durch eine Freigabe (Vier-Augen) und werden im Audit verlinkt: Jeder `llm_call` speichert die Prompt-Version.
- **Brücke zur TPR-Plattform / Skill-Proxy:** Die Bibliothek kann Prompts aus einem externen MCP-Prompt-Server beziehen, statt sie selbst zu verwalten (Konfiguration pro Organisation).
- **Projekt-Glossar:** Begriffe und Definitionen pro Projekt, die automatisch in Workshop- und Spec-Prompts einfließen. Das ist für die Fachlichkeit der Fragen der größte Qualitätshebel.

### 4.6 Herkunft und Kennzeichnung

- Jede Spec-Passage (Anforderung, Szenario, Task, Design-Abschnitt) bekommt `origin`: `AI`, `AI_EDITED`, `HUMAN`, sowie die Referenz auf den erzeugenden `llm_call`.
- UI: dezente Markierung „KI-Vorschlag“, die nach menschlicher Bearbeitung zu „KI-Vorschlag, bearbeitet von …“ wird.
- Export (OpenSpec, Confluence, PDF) trägt die Kennzeichnung als Metadaten mit.
- **Qualitätsrückmeldung:** Daumen hoch/runter mit optionalem Grund an jeder KI-Ausgabe. Das speist die Evaluation (4.7) und zeigt dem Team, dass Feedback ankommt.

### 4.7 Evaluation (Welle 2)

- Ein kleines Evaluationsset pro Zweck (Beispiel-Tickets mit erwarteten Fragen bzw. Spec-Eigenschaften) läuft beim Wechsel von Modell oder Prompt-Version und vergleicht mit der aktiven Version.
- Ergebnis als Bericht im Admin-Bereich; ein Wechsel ohne Bericht ist möglich, wird aber im Audit vermerkt.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Routing nach Datenklasse
  Angenommen Projekt KFZ hat data_class CONFIDENTIAL und erlaubt nur den Anbieter "azure-eu"
  Wenn ein Workshop in Projekt KFZ eine Frage erzeugt
  Dann geht der Aufruf an "azure-eu" und llm_call speichert Anbieter, Modell, Projekt und Kosten

Szenario: Anbieter passt nicht zur Datenklasse
  Angenommen der Anbieter "public-api" erlaubt höchstens INTERNAL
  Wenn ein Projekt mit CONFIDENTIAL "public-api" in die Richtlinie aufnehmen will
  Dann lehnt SpecLab die Richtlinie mit einer verständlichen Begründung ab

Szenario: PII wird maskiert
  Angenommen pii_mode ist MASK
  Wenn eine Workshop-Antwort die IBAN DE89370400440532013000 enthält
  Dann enthält der Prompt an den Anbieter einen Platzhalter statt der IBAN
  Und die Antwort im UI zeigt wieder den Originalwert

Szenario: Budget ausgeschöpft
  Angenommen das Monatsbudget von Projekt X ist erreicht
  Wenn eine Spec generiert werden soll
  Dann erscheint die Meldung "KI-Budget dieses Monats erreicht" und die manuelle Bearbeitung bleibt möglich

Szenario: Herkunft bleibt sichtbar
  Angenommen ein Szenario wurde von der KI erzeugt und danach von Lena bearbeitet
  Wenn die Spec als OpenSpec exportiert wird
  Dann trägt das Szenario die Herkunft "AI_EDITED" mit Verweis auf Lena
```

## 6. Risiken

- **Modellunterschiede:** Prompts sind heute auf Claude abgestimmt. Andere Modelle liefern anderes JSON-Verhalten. Gegenmittel: strukturierte Ausgabe (JSON-Schema) pro Zweck und die Evaluation aus 4.7.
- **PII-Erkennung ist nie vollständig.** Die Richtlinie muss das klar sagen; `BLOCK` ist für `STRICTLY_CONFIDENTIAL` Pflicht.
- **Preistabellen veralten.** Kosten sind als Schätzung gekennzeichnet; Abgleich mit Anbieterrechnung bleibt beim Einkauf.

## 7. Offene Fragen

- Welcher Anbieter wird im Pilot zuerst gebaut (siehe Übersicht, offene Entscheidung 3)?
- Sollen Prompt-Änderungen auf Projektebene vom Projekt-Admin oder nur vom Org-Admin freigegeben werden?
