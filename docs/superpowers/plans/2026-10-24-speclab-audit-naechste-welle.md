# SpecLab: Audit und nächste Produktwelle

**Stand:** 2026-10-24  
**Ziel:** Fachliche Qualität und Bedienbarkeit stärken, technische Risiken reduzieren und eine überprüfbare Reihenfolge für die nächste Produktwelle festlegen.

> Historischer Plan vom 2026-10-24. Der aktuelle Stand, die neue Vollständigkeitsprüfung und die nächste Priorisierung stehen im [Plan vom 2026-10-25](./2026-10-25-speclab-qualitaet-und-wartung.md).

## Doing – in diesem Durchgang erledigt

- [x] **Projektladen im Frontend sichtbar machen:** `ProjectProvider` zeigte Fehler von `/api/projects` nicht an. Projektumschalter zeigt jetzt einen verständlichen Fehler und eine Wiederholen-Aktion; vorhandene Projekte bleiben bei einem Refresh-Fehler nutzbar.
- [x] **Regression absichern:** Vitest prüft, dass der Fehler erscheint und nach einem erfolgreichen Retry verschwindet. Logout-Test sucht jetzt gezielt seine eigene Fehlermeldung, da mehrere Alerts gleichzeitig möglich sind.
- [x] **Stabile Backend-Patchversion aktualisieren:** Spring Boot `4.1.1` → `4.1.2`.
- [x] **Frontend-Produktversion angleichen:** npm-Paket `0.0.0` → `0.1.0`, passend zum Maven-Artefakt.
- [x] **Dependency-Wartung automatisieren:** Dependabot prüft npm, Maven, Docker und GitHub Actions wöchentlich; npm gruppiert Minor-/Patch-Updates.
- [x] **Sicherheitsprüfung in CI:** `npm audit --audit-level=high` läuft vor Lint und Build.
- [x] **Aktualitätsprüfung dokumentieren:** Aktive stabile Versionen und bewusst verschobene Major-Updates sind in `docs/09-verbesserungen-und-befunde.md` festgehalten.

## Verbesserungen – priorisierter Umsetzungsplan

### P0 – vor breiter Nutzung

1. ~~**Login-Sperre verteilen und betreibbar machen**~~ **erledigt:** PostgreSQL-Upsert mit SHA-256-Schlüsseldigest, Ablaufzeit und stündlichem Cleanup; Instanzen teilen sich einen atomaren Zähler. Integrationstests decken Parallelität, Instanzsicht, Ablauf, Zeitfenster und Reset ab.
2. ~~**Echte Backend-E2E-Smokes**~~ **umgesetzt:** eigener Compose-Projektname pro CI-Lauf, Health-Wait, Bootstrap-Admin und Live-Requests ueber den Frontend-Proxy fuer Login, 401, CSRF, Projektanlage und Projektliste. Nur das isolierte Compose-Volumen wird entfernt.
3. ~~**Abhängigkeitssicherheit backendweit**~~ **umgesetzt:** separater Trivy-Job scannt Maven-POM und Abhängigkeiten gegen die GitHub Advisory Database für Maven; High/Critical schlägt fehl, JSON-Bericht wird als Artefakt gesichert. Kein NVD-Key erforderlich. Der lokale Scan meldete 0 High/Critical-Befunde.
4. ~~**Stabile Audit-Paginierung**~~ **erledigt:** `/api/audit` mappt `Page` auf `AuditPageResponse`; API-Schema und Integrationstest verlangen stabile Metadaten und schließen interne `pageable`-/`sort`-Details aus.
5. ~~**Mockito-Test-Agent**~~ **umgesetzt:** Surefire laedt den Mockito-Agenten explizit ueber die aufgeloeste Testabhaengigkeit.

### P1 – fachlicher Kern und tägliche Bedienung

6. **Regelbasierte Spezifikationsprüfung**
   - Vor Review deterministisch auf fehlende Akzeptanzkriterien, offene Fragen, nicht nachvollziehbare Annahmen, unaufgelöste Abhängigkeiten und unklare Begriffe prüfen.
   - Ergebnis mit Fundstelle, Schweregrad und Begründung anzeigen; KI darf Befunde ergänzen, aber keine Regelprüfung ersetzen.
   - Geschäftsnutzen: weniger Rückfragen und Review-Schleifen. Tests für Grenzfälle je Regel und für Versionsstabilität.
7. **Versionsvergleich für Specs**
   - Zwei Versionen nebeneinander bzw. als Inline-Diff vergleichen, geänderte Anforderungen und Akzeptanzkriterien hervorheben und Änderungsgrund/Quelle verlinken.
   - Fachliche Abnahme: Nutzer kann erklären, was sich seit einer Freigabe geändert hat und ob Folgefreigabe nötig ist.
8. **Sichtbare Lade-, Fehler- und Leerzustände im Frontend vereinheitlichen**
   - `ProjectsPage`/`KnowledgePage` und übrige API-Seiten systematisch prüfen; wiederverwendbare Fehler- und Retry-Ansicht.
   - API-Aufrufe schrittweise auf React Query heben: Query Keys enthalten Projekt-ID, Mutationen invalidieren genau betroffene Queries, Projektwechsel darf keine alten Daten zeigen.
   - Tests: Fehler, Retry, stale response nach Projektwechsel, Ladezustand, leere Liste.
9. **Volltextsuche über Specs und freigegebenes Projektwissen**
   - PostgreSQL-Volltextindex mit Projektrechte-Filterung; Suchtreffer zeigen Ausschnitt, Version und Quelle.
   - Abnahmekriterien: keine projektübergreifenden Treffer ohne Mitgliedschaft; Relevanz sortiert; Suche bei Umlaute/Beugungen getestet.

### P2 – Teamsteuerung und Ausbau

10. **Workflow-Kennzahlen**: Durchlaufzeit bis Freigabe, Wartezeit je Gate, Rücksprünge und Engpässe aus Workflow-Ereignissen; Definitionen und Ausschlüsse fachlich dokumentieren.
11. **Benachrichtigungs-Inbox**: Freigabe wartet auf mich, Änderungen angefordert, Frist bald fällig; gelesen/ungelesen, Projektfilter und klare Zuständigkeit.
12. **KI-Nutzungsübersicht**: Aufrufe, Tokens, Laufzeit und Kosten je Projekt/Zweck. Nur rollenbasiert aggregiert und ohne Promptinhalte; Kostenmodell versionieren.
13. **Befehlspalette und Tastaturbedienung**: Suche, Navigation und häufige Aktionen über Strg/Cmd+K; Fokusführung und Screenreader testen.

## Dependency-Entscheidungen

- Spring Boot: `4.1.2` aktualisiert (Patchrelease).
- Spring AI `2.0.1`, Spring Modulith `2.1.1` und springdoc `3.1.1` sind aktuelle stabile Linien laut Maven-/Spring-Metadaten am Prüftag.
- TypeScript bleibt bei `5.9.3`: das aktuelle `openapi-typescript 7.13.0` deklariert `typescript: ^5.x`. TypeScript `7.0.2` löst daher einen Peer-Konflikt aus. Upgrade erst nach kompatibler Generator-Version und vollständigem Typ-/Build-Lauf.
- `@types/node` bleibt auf 24.x passend zum Container `node:24-alpine`; Node 26-Typen würden die Runtime-APIs nicht mehr korrekt abbilden.
- Anthropic `claude-sonnet-5` ist laut aktuellem Modellstatus aktiv. Modellwechsel erst nach erneuter Prüfung von Spring-AI-Adapter, Kosten, Latenz und fachlicher Ausgabequalität.
- Java 21 bleibt die CI-/Build-Baseline. Java 25 ist ein eigener Kompatibilitätslauf für Testcontainers, Build-Image und Produktion.

## Abnahme dieses Durchgangs

- [x] Frontend Lint, TypeScript-Build, Vitest (198 Tests) und Playwright E2E (10 Tests) erfolgreich.
- [x] Backend `mvn verify` erfolgreich unter Spring Boot 4.1.2 (679 Tests).
- [x] `npm audit` ohne hohe/kritische Schwachstellen.
- [x] CI-Konfiguration, Dependabot-YAML und Docker-Compose-Konfiguration geprüft.
- [x] Befunde in `docs/09-verbesserungen-und-befunde.md` aktualisiert.
- [x] Compose-Live-Smoke-Skript, isolierter CI-Lauf, Maven-CVE-Job und expliziter Mockito-Agent ergaenzt.
- [x] Compose-Live-Smoke bestanden (lokaler Port-Override; bestehende Container nicht beruehrt). Ein echter Compose-Bug wurde behoben: Bootstrap-Admin-Variablen fehlten im Backend-Container.
- [x] Backend `mvn verify`: 679 Tests, keine Fehler; expliziter Mockito-Agent aktiv.
- [x] Trivy-Lauf mit GitHub Advisory Database für Maven abgeschlossen; Findings und Schwelle geprüft.
