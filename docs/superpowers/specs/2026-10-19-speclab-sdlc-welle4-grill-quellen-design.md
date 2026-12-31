# SDLC-Workflow Welle 4 – Grill und Spec mit Quellen (Welle-Design)

**Datum:** 2026-10-19 · **Übergeordnet:** [KI-gestützte Spezifikationsarbeit](2026-10-18-speclab-ki-sdlc-workflow-design.md), Abschnitt 8, Punkt 4
**Baut auf:** Welle 1 (Modellwahl, `a91763c`), Welle 2 (Rückfluss, `cfe5902`), Welle 3 (Wissensbasis 2.0, `0f171e5`)

## 1. Umfang dieser Welle

1. **Empfohlene Antwort je Grill-Frage.** Zu jeder KI-Frage liefert die KI eine empfohlene Antwort. Die Person übernimmt sie mit einem Klick oder ändert sie. Die Empfehlung ist nie eine automatisch gespeicherte Entscheidung.
2. **`/grill-with-docs`-Vorschläge.** Im Modus „mit Doku“ erzeugt jede Frage zusätzlich höchstens drei Vorschläge (Glossar oder Entscheidung). Sie landen als `PROPOSED` in der Wissensbasis, mit Herkunft auf Ticket. Der Event-Weg hält das Modul `workshop` frei von einer direkten Abhängigkeit auf `knowledge`.
3. **Quellen und Annahmen in der Spec.** Jede Anforderung nennt ihre Quellen (Wissensbasis-ID oder `Pfad:Zeile`). Unbelegte Quellen werden verworfen. Eine Anforderung ohne gültige Quelle wird als Annahme im Abschnitt „Annahmen“ der Spec geführt, nicht erfunden. Die Spec-Markdown-Ausgabe zeigt Quellen und Annahmen.

## 2. Entscheidungen

- **Quellenformat:** Wissensbasis-Verweis als `kb:<uuid>` (nur Einträge des eigenen Projekts, Status `ACCEPTED`). Code-Verweis als `Pfad:Zeile`, wobei die Syntax geprüft, die Existenz aber nicht gegen Git verifiziert wird (Welle 4 liest keinen Code neu). Alles andere wird verworfen.
- **Speicherung:** Quellen je Anforderung und Annahmen je Spec-Version als JSON-Spalten (wie bestehende `sources`/`decision_topics`). Migration `V19__sdlc_welle4.sql`.
- **Modus „mit Doku“:** `withDocs` ist ein Query-Parameter auf `POST /api/workshop/.../next`, kein Sitzungszustand. So gilt er nur für die angeforderte Frage.
- **Unveränderlichkeit:** Freigegebene Versionen bleiben unverändert; die Quellen werden nur beim Erzeugen (Entwurf) geschrieben.
- **Rechte:** Empfehlungen und Vorschläge laufen unter der handelnden Persona aus der Sitzung. Ablehnen oder Annehmen von Vorschlägen bleibt bei der bestehenden Wissensbasis-API.

## 3. Nicht-Ziele dieser Welle

- Keine Befehlseingabe als Text (`/grill-me` als Eingabe). Die Modi laufen über Schaltflächen in der Werkstatt.
- Keine Prüfung der Code-Zeilen gegen den Repository-Stand.
- Keine Modellwahl pro Phase; die Auswahl aus Welle 1 bleibt unverändert.
- `/to-tickets`, Spec-Übergabe-Paket und `/retro` gehören zu Welle 5 bzw. 6.

## 4. Akzeptanzkriterien dieser Welle

- Eine Grill-Frage hat eine `recommendedAnswer`, die nach dem Speichern der Nachricht sichtbar bleibt; ohne Empfehlung der KI bleibt das Feld leer.
- Im Modus „mit Doku“ entstehen PROPOSED-Einträge der Arten `GLOSSARY`/`DECISION` mit `originWorkItemId`; ohne den Modus keine.
- Erfundene Quellen (unbekannte `kb:`-IDs, falsches Format) werden verworfen; Anforderungen ohne gültige Quelle erscheinen in den Annahmen.
- Die Spec-Markdown-Ausgabe enthält die Quellen je Anforderung und den Abschnitt „Annahmen“.
