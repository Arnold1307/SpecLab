# SpecLab: Qualitätsprüfung und Wartungswelle

**Stand:** 2026-10-25  
**Produktversion:** 0.1.1  
**Ziel:** Fachliche Specs vor dem Review verlässlicher bewerten und den stabilen Softwarestand aktuell halten.

## Doing – in diesem Durchgang

- [x] Qualitätsampel um `COMPLETENESS` erweitert. Ohne Anforderungen ist die Bewertung rot; fehlendes „Warum“ oder „Was“ wird als gelb mit konkretem Hinweis gemeldet.
- [x] Regressionstests für leere Specs, fehlenden Projektkontext und den vollständigen grünen Pfad ergänzt.
- [x] Backend- und Frontend-Paketversion von `0.1.0` auf `0.1.1` angehoben; Docker-JAR-Pfad synchronisiert.
- [x] Spring AI `2.0.1` → `2.0.2`, Anthropic Java Client `2.52.0` → `2.72.0` (von Spring AI 2.0.2 erwartete Core-API), springdoc `3.1.1` → `3.2.0` und Maven Dependency Plugin `3.10.0` → `3.11.0` sowie Enforcer `3.6.1` → `3.6.3` aktualisiert.
- [x] nginx auf das stabile, gepinnte Alpine-Image `1.30.6-alpine` aktualisiert.
- [x] Backend `mvn verify`: 681 Tests ohne Fehler.
- [x] Backend- und Frontend-Container erfolgreich gebaut.
- [x] Frontend Lint, Produktionsbuild und Vitest erfolgreich (53 Dateien, 199 Tests).
- [x] `npm audit --audit-level=high`: keine Schwachstellen.
- [x] Findings und Versionsentscheidungen in `docs/09-verbesserungen-und-befunde.md` konsolidieren.

## Fachliche und technische Verbesserungen – nächste Reihenfolge

### P0 – Qualitätsregeln belastbar machen

1. ~~**Vollständige Spec-Prüfung ausbauen:**~~ **umgesetzt:** `DEPENDENCIES` (unaufgelöste oder selbstreferenzierende Abhängigkeiten, RED, verlinkt auf die Anforderung) und `ASSUMPTIONS` (leere oder unter 15 Zeichen kurze Annahmen, GELB) ergänzt; Fehlende Szenarien und Begriffe waren bereits Checks (`TESTABILITY`, `CLARITY`). Tests in `SpecQualityServiceTest`. Offen laut Plan: Begründung der Annahmen gegen Quellen. Ursprünglicher Text: fehlende Akzeptanzszenarien, unaufgelöste Anforderungen-Abhängigkeiten und unbelegte Annahmen als konkrete, verlinkte Befunde anzeigen. Regeln müssen deterministisch bleiben und dürfen redaktionelle Hinweise nicht als Fakten darstellen.
2. **Qualitätsregeln fachlich validieren:** Schwellenwerte gemeinsam mit Product Ownern definieren; Quellenquote nicht als pauschales Qualitätsurteil verwenden, weil nicht jede Anforderung eine externe Quelle benötigt.
3. ~~**Review-Sperren erklären:**~~ **umgesetzt:** Die Ablehnung nennt die offenen Befunde mit Begründung. Eine bewusste Einreichung trotz Hinweisen braucht eine Begründung (mind. 10 Zeichen), die im Audit-Log als `SPEC_SUBMITTED_WITH_FINDINGS` mit Befundcodes steht. Die Dialogmaske verlangt die Begründung. Ursprünglicher Text: vor Statuswechsel die blockierenden Befunde mit Fundstelle und nächster Aktion zeigen; bewusste Ausnahme begründen und revisionssicher protokollieren.

### P1 – Spezifikationsarbeit und Frontend

4. **Versionsvergleich:** Änderungen an Zweck, Anforderungen und Szenarien zwischen freigegebenen Versionen als Diff mit Quelle/Änderungsgrund markieren.
   - **Umgesetzt (Stufe 1):** `GET /api/specs/{vid}/compare/{otherVid}` mit strukturiertem Vergleich (Zweck, Umfang, Anforderungen nach Schlüssel, geänderte Felder, Annahmen); Panel im Spec-Tab mit deutschen Hinweisen. Tests: `SpecComparisonTest`, `SpecApiTest`, `SpecComparePanel.test.tsx`. Offen: Zeichenweise Diff einzelner Texte und Verlinkung der Änderungsgründe/Quellen (Abnahme laut Plan).
5. **Suche über freigegebene Specs und Projektwissen:** PostgreSQL-Volltextsuche, Ausschnitt und Version im Treffer, Projektberechtigungen in jeder Suchabfrage durchsetzen.
   - **Umgesetzt (Stufe 1 & Typfilter):** Endpunkt `GET /api/projects/{id}/search` mit PostgreSQL-Volltext (`german`), Ausschnitt mit Markierung, Version und Quelle, Projektberechtigung vor jeder Abfrage, Migration V25 mit partiellen GIN-Indizes. Filter nach Typ (`ALL`, `SPEC`, `KNOWLEDGE`) im Backend (`SearchController`, `SearchService`) und im Frontend (`SearchPage.tsx`) integriert und abgesichert (`SearchApiTest`, `SearchPage.test.tsx`). Offen: Wiki- und Repo-Inhalte.
6. **Frontend-Lade- und Fehlerzustände vereinheitlichen:** Seiteninventar erstellen, Retry und leere Zustände standardisieren und Projektwechsel gegen verspätete Antworten absichern.
   - **Teilweise umgesetzt:** Einstellungsseite und Wissens-Detailansicht zeigen Ladefehler über die gemeinsame `ErrorNote` mit „Erneut versuchen“ (Test für den Wiederholen-Ablauf). Außerdem auf `ErrorNote` mit Wiederholen umgestellt: Auditprotokoll, Versionen (Freigegebene Specs) und Admin-Benutzerliste; Tests für Wiederholen in `AdminUsersPage.test.tsx` und `AdminSettingsPage.test.tsx`. Ebenfalls `ErrorNote` mit Wiederholen: Board-Fehler in `AcceptancesPage` und Ladefehler der Compliance-Ansicht (Test im `ComplianceTraceTab.test.tsx`). `RetroTab` zeigt bewusst einen Aktionsfehler (Start der Retro) als Textzeile. Projektwechsel-Schutz: Alle projektabhängigen React-Query-Abfragen führen die Projekt-ID im Key (geprüft). Die einzige Effekt-basierte Projektladung (Wissensseite) verwirft verspätete Antworten über ein `active`-Flag. Regressionstest `src/api/projectScopedQueries.test.ts` scannt den Quellcode nach Abfragen ohne Projekt im Key.
7. **Tastaturbedienung und Barrierefreiheit:** Fokusreihenfolge, Dialogfokus, Kontrast und Screenreader-Namen prüfen; danach Such-/Aktionspalette mit `Strg/Cmd+K` ergänzen.
   - **Teilweise umgesetzt:** Befehlspalette mit Strg/Cmd+K (`CommandPalette.tsx`, Tests `CommandPalette.test.tsx`). Fokusrückgabe beim Schließen der Befehlspalette implementiert und getestet. axe-Prüfung für die neuen Funktionen (Palette, Suche, Versionsvergleich, Einreichungsdialog) in `a11yNewFeatures.test.tsx`. Offen: Fokusreihenfolge der Seiten, Kontrast (manuell oder per Browser-Lauf), Gesamtprüfung aller Seiten.

### P2 – Team- und Betriebsfunktionen

8. **Benachrichtigungs-Inbox** für wartende Reviews, Änderungswünsche und Fristen mit Projektfilter und Zuständigkeit.
9. **Workflow-Kennzahlen** für Durchlaufzeit, Wartezeit und Rücksprünge; Definitionen transparent dokumentieren.
10. **KI-Nutzung je Projekt/Zweck** aggregiert nach Aufrufen, Tokens und Laufzeit; keine Promptinhalte in der Auswertung.
11. **Java-25- und PostgreSQL-18-Migration separat prüfen:** Testmatrix, Backup/Restore und Upgrade-Runbook vor einer Major-Umstellung.

## Versionsentscheidungen

- Spring Boot bleibt auf 4.1.2, der aktuellen stabilen Patchlinie im vorherigen Audit; keine Vorabversion übernehmen.
- Spring AI 2.0.2 ist ein stabiles Update innerhalb der 2.0-Linie. 2.1.0 war zum Auditzeitpunkt noch Release Candidate.
- springdoc 3.2.0 unterstützt Spring Boot 4 laut Projektkompatibilitätsmatrix.
- Anthropic Java Client ist auf 2.72.0 synchronisiert, passend zur von Spring AI 2.0.2 verwendeten Core-API. Version 3.x bleibt wegen des Major-Sprungs zurückgestellt.
- TypeScript bleibt auf 5.9.3, weil `openapi-typescript` die 5.x-Peer-Range verwendet. `@types/node` bleibt auf Node 24 abgestimmt.
- PostgreSQL bleibt auf Major 17; nginx ist auf die stabile Version 1.30.6 gepinnt. Der Mainline-Zweig wird nicht in die Produktionsbasis übernommen.

## Abnahme

- [x] `mvn verify` grün und Qualitätsregel-Tests enthalten.
- [x] Frontend Lint, TypeScript-Build und Vitest grün (Playwright E2E nicht erneut ausgeführt).
- [x] npm Audit ohne Schwachstellen; Trivy-Gate läuft unverändert in CI.
- [x] Frontend- und Backend-Container bauen erfolgreich.
- [x] API-Schema/Frontend-Typen bleiben kompatibel (Submit-Request und Vergleich sind in `schema.d.ts` bzw. `specCompareApi.ts` nachgeführt).
- [x] Doku aktualisiert: Befundliste, Roadmap, API-Referenz, Betriebsdoku.
