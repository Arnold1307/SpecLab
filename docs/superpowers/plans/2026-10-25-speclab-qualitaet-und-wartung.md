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
   - **Umgesetzt (Stufe 1):** `GET /api/specs/{vid}/compare/{otherVid}` mit strukturiertem Vergleich (Zweck, Umfang, Anforderungen nach Schlüssel, geänderte Felder, Annahmen); Panel im Spec-Tab mit deutschen Hinweisen. Tests: `SpecComparisonTest`, `SpecApiTest`, `SpecComparePanel.test.tsx`.
   - **Umgesetzt (Wort-Diff und Herkunft):** Bei geänderten Titeln, Texten sowie „Warum/Was“ liefert die API alten und neuen Wortlaut; das Panel zeigt Wort-Diffs mit `<del>`/`<ins>` und Screenreader-Kennzeichnung. Bei geänderten Quellen liefert der Vergleich die alten und neuen Quellenlisten (`sourcesBefore`, `sourcesAfter`), die das Panel direkt gegenüberstellt. API-Beschreibung in `docs/06-api-reference.md` aktualisiert. Quellen werden als gespeicherte Referenzen angezeigt; klickbare Verlinkung braucht noch ein vereinbartes Ziel für jeden Quellentyp.
5. **Suche über freigegebene Specs und Projektwissen:** PostgreSQL-Volltextsuche, Ausschnitt und Version im Treffer, Projektberechtigungen in jeder Suchabfrage durchsetzen.
   - **Umgesetzt (Stufe 1 & Typfilter):** Endpunkt `GET /api/projects/{id}/search` mit PostgreSQL-Volltext (`german`), Ausschnitt mit Markierung, Version und Quelle, Projektberechtigung vor jeder Abfrage, Migration V25 mit partiellen GIN-Indizes. Filter nach Typ (`ALL`, `SPEC`, `KNOWLEDGE`) im Backend (`SearchController`, `SearchService`) und im Frontend (`SearchPage.tsx`) integriert und abgesichert (`SearchApiTest`, `SearchPage.test.tsx`). Offen: Wiki- und Repo-Inhalte.
6. **Frontend-Lade- und Fehlerzustände vereinheitlichen:** Seiteninventar erstellen, Retry und leere Zustände standardisieren und Projektwechsel gegen verspätete Antworten absichern.
   - **Teilweise umgesetzt:** Einstellungsseite und Wissens-Detailansicht zeigen Ladefehler über die gemeinsame `ErrorNote` mit „Erneut versuchen“ (Test für den Wiederholen-Ablauf). Außerdem auf `ErrorNote` mit Wiederholen umgestellt: Auditprotokoll, Versionen (Freigegebene Specs) und Admin-Benutzerliste; Tests für Wiederholen in `AdminUsersPage.test.tsx` und `AdminSettingsPage.test.tsx`. Ebenfalls `ErrorNote` mit Wiederholen: Board-Fehler in `AcceptancesPage` und Ladefehler der Compliance-Ansicht (Test im `ComplianceTraceTab.test.tsx`). `RetroTab` zeigt bewusst einen Aktionsfehler (Start der Retro) als Textzeile. Projektwechsel-Schutz: Alle projektabhängigen React-Query-Abfragen führen die Projekt-ID im Key (geprüft). Die einzige Effekt-basierte Projektladung (Wissensseite) verwirft verspätete Antworten über ein `active`-Flag. Regressionstest `src/api/projectScopedQueries.test.ts` scannt den Quellcode nach Abfragen ohne Projekt im Key.
   - **Nachgezogen (Fehlerzustände):** „Meine Tage“ blieb bei einem Fehler dauerhaft im Skeleton; jetzt `ErrorNote` mit Wiederholen (Test in `MyDayPage.test.tsx`). Das Board zeigte bei Fehlern eine leere Seite; jetzt Fehlermeldung mit Wiederholen, beim Laden ein Skeleton (Test in `BoardPage.test.tsx`). Workflow-Board, Workflow-Status und Template-Auswahl zeigen Fehler über `ErrorNote` mit Wiederholen statt Rohtext bzw. ohne Wiederholen.
   - **Nachgezogen (Review):** `ReviewTab` zeigt Lade- und Fehlerzustände für Spec und Freigabe; beide Fehler bieten Wiederholen. Ein Qualitätsfehler wird neben der weiterhin nutzbaren Freigabe mit Wiederholen angezeigt.
   - **Seiteninventar nachgezogen (Projekte, Tokens, Neues Feature):** Projekte und Tokens bieten bei Fehlern der Listenabfrage Wiederholen. Fehler beim Laden von Mitgliedern oder Gruppen-Mappings werden sichtbar und sind erneut ladbar. „Neues Feature“ zeigt Lade- und Fehlerzustände für Ticketliste und ausgewählte Ticketdetails; beide Fehler bieten Wiederholen. Mutationfehler beim Anlegen bleiben sichtbar.
7. **Tastaturbedienung und Barrierefreiheit:** Fokusreihenfolge, Dialogfokus, Kontrast und Screenreader-Namen prüfen; danach Such-/Aktionspalette mit `Strg/Cmd+K` ergänzen.
   - **Teilweise umgesetzt:** Befehlspalette mit Strg/Cmd+K (`CommandPalette.tsx`, Tests `CommandPalette.test.tsx`). Fokusrückgabe beim Schließen der Befehlspalette implementiert und getestet. axe-Prüfung für die neuen Funktionen (Palette, Suche, Versionsvergleich, Einreichungsdialog) in `a11yNewFeatures.test.tsx`.
   - **Umgesetzt (Kontrast und Namen):** Eingabefeld-Ränder erreichten nur 1,5:1 bzw. 1,7:1 (WCAG 1.4.11); `--input` ist in beiden Designs auf mind. 3:1 angehoben. Schließen-Schaltflächen von Dialog und Seitenleiste hatten den englischen Namen „Close“, jetzt „Schließen“ (Test `a11yBaseline.test.tsx`). Alle Textpaare beider Designs werden in `scripts/check-theme-contrast.mjs` geprüft, das `npm run test` nach Vitest ausführt (jsdom kann keinen Kontrast berechnen).
   - **Browser-Prüfung (Playwright, Chromium):** `e2e/keyboard.spec.ts` prüft Skip-Link (Fokus auf `#main`), Befehlspalette (Fokus im Suchfeld, Fokusrückgabe bei Escape), Schließen-Button per Tastatur und axe auf `/audit` und `/suche`. Gesamte E2E-Suite: 15/15 grün.
   - **Screenreader-Namen ergänzt:** Papierkorb-Aktionen zum Entfernen von Projektmitgliedern, SSO-Mappings und API-Tokens haben jetzt jeweils einen Namen mit dem betroffenen Eintrag. Die Aktualisieren-Schaltfläche des Workflow-Boards hatte bereits einen Namen.
   - **Fokusfolge vereinfacht:** Jede Workflow-Board-Karte hatte zwei Links mit demselben Ziel (Ticket-Schlüssel und Titel). Der Schlüssel ist jetzt Metadatum; der Titel bleibt der eine Ticket-Link.
   - **Bereits per Playwright/axe abgedeckt:** Audit und Suche (`keyboard.spec.ts`), Spec-Ticketvorschau und Rückfragen (`spec-plan.spec.ts`), Spec-Retro-Einstieg (`spec-retro-entry.spec.ts`) sowie Retro-Tab (`retro.spec.ts`). Für diese Bereiche existieren bereits API-Fixtures.
   - **Offen:** Tastatur-Fokusfolge über die Seiten hinweg sowie axe-/Tastaturprüfung für Board und Workflow-Board. Weitere Werkstatt-Tabs (Übersicht, Workshop, Review, Abnahme und Release) brauchen eigene Zustands-Fixtures und Prüfungen.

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
