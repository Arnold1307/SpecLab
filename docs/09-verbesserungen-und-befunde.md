# Verbesserungen und Befunde (Stand 2026-10-25)

> Aktueller Umsetzungsplan: [`2026-10-25-speclab-qualitaet-und-wartung.md`](superpowers/plans/2026-10-25-speclab-qualitaet-und-wartung.md). Die folgenden älteren Audit-Abschnitte dokumentieren Historie; bei abweichenden Aussagen gilt der jüngste Nachtrag.

## Aktueller Stand (2026-10-25)

- **Fachlicher Bug behoben:** Die Qualitätsampel behandelte eine Spec ohne Anforderungen als testbar, weil alle vorhandenen Anforderungen (keine) Szenarien hatten. Neue `COMPLETENESS`-Regel stuft fehlende Anforderungen rot ein und fehlenden Zweck/Umfang gelb. Backend-Regressionstests und ein Frontend-Darstellungstest sichern das ab.
- **Produktversion:** Backend und Frontend sind auf `0.1.1` synchronisiert; Backend-Container verwendet den passenden JAR-Namen.
- **Aktualisiert:** Spring AI `2.0.2`, dazu kompatibler Anthropic Java Client `2.72.0`, springdoc `3.2.0`, Maven Dependency Plugin `3.11.0`, Maven Enforcer `3.6.3` und nginx `1.30.6-alpine`. Der Testlauf hat die alte SDK-Pinnung als binär inkompatibel aufgedeckt.
- **Verifiziert:** Backend `mvn verify` erfolgreich (681 Tests); Frontend Lint und Produktionsbuild erfolgreich; Vitest 199 Tests erfolgreich; `npm audit --audit-level=high` meldet 0 Schwachstellen. Backend- und Frontend-Docker-Images bauen erfolgreich.

- **Spec-Qualität erweitert:** Zwei neue deterministische Regeln. `DEPENDENCIES` meldet eine Abhängigkeit auf eine nicht vorhandene oder die eigene Anforderung (ROT). `ASSUMPTIONS` meldet leere oder unter 15 Zeichen kurze Annahmen (GELB). Neun Prüfungen insgesamt, siehe [06-api-reference](06-api-reference.md).
- **Einreichung mit Befunden nachvollziehbar:** Die Ablehnung nennt die offenen Befunde. Eine bewusste Einreichung braucht eine Begründung (mind. 10 Zeichen), die als Audit-Aktion `SPEC_SUBMITTED_WITH_FINDINGS` protokolliert wird. Die Dialogmaske verlangt die Begründung.
- **Versionsvergleich (erste Stufe):** `GET /api/specs/{vid}/compare/{otherVid}` und ein Panel im Spec-Tab zeigen Zweck- und Umfangsänderungen, neue und entfernte Anforderungen, geänderte Felder und Annahmen. Versionen fremder Work Items liefern 404.
- **Fehlerdarstellung vereinheitlicht:** Ladefehler auf Einstellungs-, Wissens-, Audit-, Versions-, Admin-, Acceptance- und Compliance-Seite zeigen die gemeinsame `ErrorNote` mit „Erneut versuchen“. Aktionsfehler bleiben Textzeilen.
- **Projektwechsel:** Ein Test prüft, dass verspätete Antworten des vorherigen Projekts nicht angezeigt werden. Die Seite montiert die Projektansicht beim Wechsel neu (`key`); der Schutz im Effekt ist eine zweite Linie. Ein Quelltext-Guard prüft, dass projektabhängige Abfragen die Projekt-ID im Key führen.
- **Volltextsuche (Stufe 1):** `GET /api/projects/{id}/search` sucht deutsch stemmend in angenommenem Wissen und freigegebenen Specs eines Projekts. Partielle GIN-Indizes (Migration V25) decken nur freigegebene Inhalte ab. Treffer zeigen Ausschnitt, Version und Quelle; die Seite `/suche` ist in der Navigation. Tests: `SearchApiTest` (Stemming, Umlaute, Entwürfe ausgeschlossen, Projektisolation, Anonymität).
- **Befehlspalette:** Strg/Cmd+K öffnet eine Seitenauswahl (Pfeiltasten, Enter, Escape). Admin-Seiten erscheinen nur für Admins. Tests: `CommandPalette.test.tsx` (Admin-Filter per Mutation geprüft). Eine Barrierefreiheitsprüfung über alle Seiten ist noch offen.
- **Barrierefreiheit (neue Funktionen):** axe-Prüfung (WCAG 2 A/AA, schwere Verstöße) für Befehlspalette, Suchseite mit Treffern, Versionsvergleich und Einreichungsdialog in `src/__tests__/a11yNewFeatures.test.tsx`. Die Prüfung schlägt an, sobald das Label der Palette fehlt. Offen: Fokusrückgabe nach dem Schließen, Kontrast (in jsdom nicht prüfbar), Gesamtprüfung aller Seiten.
- **Architektur-Fix:** Eine erste Umsetzung der Audit-Aufzeichnung hätte einen Modulzyklus `spec → audit` erzeugt. Die Spec publiziert jetzt ein Shared-Ereignis, das Audit übersetzt.
- **Verifiziert (2026-10-25, Stand dieses Eintrags):** Backend `./mvnw verify`: 702 Tests, BUILD SUCCESS. Frontend: Lint ohne Warnungen, TypeScript, Vitest 223/223, Build, Playwright-e2e 10/10.

Der folgende Abschnitt ist der historische Audit-Snapshot vom 2026-10-24. Für den aktuellen Status und die neueste Abnahme gelten die Zusammenfassung oben und der Umsetzungsplan vom 2026-10-25.

## Historischer Rückblick (2026-10-24): damalige Änderungen

| Bereich | Änderung | Nachweis |
|---|---|---|
| npm | `npm update` (innerhalb der Ranges), `npm audit fix`: 9 Schwachstellen (undici, zod über shadcn) → 0 | `npm audit` |
| npm | `cn` (Fremdpaket) durch `clsx` + `tailwind-merge` ersetzt | `src/lib/utils.ts`, Test `utils.test.ts` |
| npm | Ungenutzt entfernt: `@dnd-kit/sortable`, `@dnd-kit/utilities`, `@fontsource-variable/geist`, `cn` | `package.json` |
| npm | `shadcn` (CLI) nach `devDependencies`, `@fontsource-variable/inter` für die Schrift | `package.json` |
| Frontend | Routen per `lazy` geladen, Hauptbundle 960 kB → 423 kB (gzip 293 → 133 kB) | Build-Warnung entfallen, Test `router.test.ts` |
| Frontend | Google-Fonts-Link entfernt (keine Anfragen an Drittanbieter) | Test `index.html` |
| Container | Frontend-Build auf `node:24-alpine` (Node 24 LTS, CI nutzt `lts/*`) | `frontend/Dockerfile` |
| Backend | springdoc 3.0.0 → 3.1.1 | `backend/pom.xml` |

Verifikation (Stand Sitzung 4): Frontend `lint` ohne Warnungen, `tsc -b` und `vite build` grün, Vitest 197 Tests grün, Playwright e2e 10/10 grün. Backend `verify` grün mit 679 Tests (Sitzung 3).

## Abhängigkeiten: aktueller Stand (2026-10-25)

| Komponente | Projektstand | Entscheidung |
|---|---|---|
| Java | 21 | Java 25 separat mit CI, Testcontainers und Runtime-Images evaluieren. |
| Spring Boot | 4.1.2 | Stabile Basis; Vorabversionen nicht übernehmen. |
| Spring AI | 2.0.2 | 2.1.0-RC zum Prüftag; nächste Linie bis zum stabilen Release zurückgestellt. |
| Spring Modulith | 2.1.1 | Beibehalten. |
| Anthropic Java Client | 2.72.0 | Mit Spring AI 2.0.2 kompatibel; 3.x Major bleibt separat. |
| springdoc-openapi | 3.2.0 | Aktuelle Boot-4-kompatible Linie. |
| Flyway / PostgreSQL JDBC | Boot-verwaltet | Major-/Patchpflege über Spring-Boot-Updates. |
| TypeScript | 5.9.3 | 7.x zurückgestellt, da `openapi-typescript` die 5.x Peer-Range verlangt. |
| `@types/node` / Node-Container | 24.x | Passend zur Node-24-Runtime. |
| React / React DOM | 19.3.1 | Beibehalten. |
| Vite / Vitest / oxlint | 8.3.5 / 5.0.5 / 1.89 | Beibehalten. |
| nginx / PostgreSQL-Image | 1.30.6-alpine / 17-alpine | nginx Stable fest gepinnt; PostgreSQL-Majorwechsel mit Backup-/Restore-Plan separat. |
| Maven Dependency / Enforcer Plugins | 3.11.0 / 3.6.3 | Aktualisiert und im vollständigen Backend-Build geprüft. |

## 3. Befunde (priorisiert)

### Hoch

1. ~~**Kein Login-Schutz gegen Brute-Force.**~~ **behoben** (Sitzungen 2 und 7): `LoginThrottle` sperrt Client-IP plus Benutzername nach 5 Fehlversuchen in 15 Minuten für 15 Minuten (`429`, `Retry-After`, Audit `THROTTLED`). Zähler liegen nun in PostgreSQL, atomar aktualisiert und zwischen Backend-Instanzen geteilt. Tests: `LoginThrottleTest`, `AuthApiTest`. Details in [08-operations](08-operations.md#login-sperre).
2. ~~**`workflow.auto-approve: true` ist Standard**~~ **behoben** (Sitzung 2): Standard ist `false`, Umschalten über `SPECLAB_WORKFLOW_AUTO_APPROVE`. `ReviewFlowTest` setzt den Wert nun explizit auf `true`.
3. ~~**Verschluckte Fehler in der Workflow-Abfrage**~~ **behoben** (Sitzung 3): `WorkflowQueryService` fängt nur noch `NotFoundException` (Work Item fehlt, Karte ohne Schlüssel anzeigen), alle anderen Laufzeitfehler werden mit `log.warn` und Work-Item- und Instanz-ID geloggt. Die Liste bricht nicht ab.
4. ~~`cn` aus Fremdpaket~~ **behoben in diesem Lauf** (Tailwind-Konflikte wurden nicht aufgelöst).
5. ~~Externe Schrift von Google~~ **behoben in diesem Lauf** (DSGVO: IP-Weitergabe beim Seitenaufruf).

### Mittel

6. ~~**`@Autowired`-Feldinjektion**~~ **Fehlalarm, korrigiert** (Sitzung 3): `ApiTokenService` und `ProjectService` nutzen Konstruktor-Injection, `@Autowired` steht am primären Konstruktor, weil zusätzlich ein Konstruktor für Tests existiert. `LocalRepoAdapter` hat das `@Autowired` nur in einem Text-Fixture (Stub-Code als String), nicht im Produktionscode. Keine Änderung nötig.
7. ~~**`SecurityConfig.writeProblem` baut JSON per String-Konkatenation**~~ **behoben** (Sitzung 3): Serialisierung über Jackson (`JsonMapper`, Record `ProblemBody`), Anführungszeichen im Text können das JSON nicht mehr brechen.
8. ~~**Keine Content-Security-Policy**~~ **behoben** (Sitzung 3): CSP im `nginx.conf` mit `script-src 'self'`, `style-src 'self' 'unsafe-inline'` (React-Inline-Styles), `connect-src 'self'`, `frame-ancestors 'self'` und weiteren Direktiven. Geprüft: nginx-Container aus dem Build, Header gesetzt, Playwright-Suite 10/10 gegen den Container. Die Suite prüft keine CSP-Verletzungen in der Konsole gezielt.
9. ~~**Maven-Enforcer fehlt**~~ **behoben** (Sitzung 3): `maven-enforcer-plugin` 3.6.1 erzwingt Java `[21,)` und Maven `[3.9.0,)`.
10. ~~**Modell-ID `claude-sonnet-5`**~~ **geprüft 2026-10-24:** Laut Anthropic-Modellstatus aktiv und bis mindestens 2027-06-30 unterstützt. Kein Update nötig.
11. **Jira-Live-Check steht aus** (Roadmap Phase 3 D). Ohne Sandbox-Zugang nicht prüfbar.
12. ~~**`npm run lint` mit 16 Warnungen**~~ **0 Warnungen, Exit 0** (Sitzung 4). Die Regeln `set-state-in-effect` und `only-export-components` sind über die unten genannten Umbauten erfüllt.

### Frontend-Code (Lint-Schulden, Sitzung 4)

- ~~`only-export-components`~~ **behoben**: Context und Hooks liegen in `app/personaContext.ts` und `app/projectContext.ts`, `ROLE_LABEL` in `app/roleLabels.ts`, `formatTimeInStage` in `features/workflow/formatTimeInStage.ts`. Die shadcn-Varianten (`buttonVariants`, `badgeVariants`, `tabsListVariants`) werden nirgends importiert und sind nicht mehr exportiert. Tests mocken jetzt die neuen Module.
- ~~`set-state-in-effect`~~ **behoben** mit einem Muster: Der Effekt-Körper setzt keinen State, nur Promise-Callbacks tun das (`ProjectProvider`, `PersonaProvider`, `AdminSettingsPage`, `TokensPage`, `ProjectsPage`, `KnowledgePage`). `KnowledgePage` setzt Lade- und Fehlerzustand bei Projektwechsel während des Renderns zurück, das React-Muster für Prop-Wechsel.
- **Offen, bewusst:** Die Loader laufen weiter über Effekte und Promise-Ketten statt React Query. Das CLAUDE.md-Checklistenziel „API-Calls in useQuery/useMutation“ ist damit nicht erfüllt. Die Migration auf React Query ist der nächste saubere Schritt für diese Seiten.
- **Offen:** `ProjectProvider` schluckt Ladefehler still (`catch` ohne Anzeige). Ein Fehlerzustand im Kontext fehlt noch.
- ~~**`catch (err: any)`**~~ **behoben** (Sitzung 3): 21 Stellen auf `unknown`, Zugriff über `apiDetail(err)` und `errorMessage(err)` aus `src/api/problem.ts`. Das Verhalten bleibt gleich: Ohne `ApiError` greift der bisherige Fallback-Text.
- ~~**Fehlende Feldfehler in den API-Helfern**~~ **Bug, behoben** (Sitzung 3): `knowledgeApi`, `projectApi`, `ssoApi`, `tokenApi` lasen `errBody.code`, das Backend sendet `fields` (`GlobalExceptionHandler`). Validierungsmeldungen pro Feld gingen dadurch verloren. Test: `api/problem.test.ts`.
- **Große Dateien**: `KnowledgePage.tsx` (622 Zeilen), `ProjectsPage.tsx` (488). Richtwert aus [05-code-quality](05-code-quality.md) ist unter 100 Zeilen pro Komponente.
- `ProjectProvider` und `PersonaProvider` ignorieren Fehler still (`catch { // ignore }`). Ein Fehler beim Laden der Projekte fällt nicht auf.

### Betrieb und Prozess

- **Kein Dependency-Monitoring** (Dependabot/Renovate). Die Updates in diesem Lauf sind manuell. Vorschlag: Renovate mit monatlichem Zeitplan, Majors nur als eigene PRs.
- `npm audit --audit-level=high` und Trivy für Maven-Abhängigkeiten (High/Critical) laufen in getrennten CI-Jobs.
- **e2e nur mit gemockter API.** Das ist für CI richtig, aber ein Smoke-Test gegen das echte Backend (Compose) fehlt.
- **Lasttest** (`docs/LOAD_TEST.md`) nicht in der Pipeline.

## 4. Feature-Ideen

Aus dem Ist-Stand und der Roadmap abgeleitet. Geordnet nach Nutzen für Fachbereich und Team.

**Fachlich**

- **Versionsvergleich mit Diff** (Roadmap, „Version comparison“): `VersionsPage` existiert, es fehlt die Gegenüberstellung zweier Spec-Versionen mit „was hat sich geändert und warum“.
- **Volltextsuche über Specs und Wissen**: PostgreSQL `tsvector` mit GIN-Index. Keine neue Infrastruktur nötig.
- **Workflow-Kennzahlen** (Roadmap „Workflow analytics“): Zeit bis Freigabe und Engpässe. Die Daten liegen schon in `workflow_events`.
- **KI-Nutzung und Kosten**: Token-Verbrauch und Kosten pro Zweck aus `llm_call` (Audit-Tabelle vorhanden). Das ist Roadmap-Punkt „AI usage analytics“.
- **Regelbasierte Spec-Prüfung vor dem LLM**: Vollständigkeit (Akzeptanzkriterien, offene Fragen, Abhängigkeiten) deterministisch prüfen. Günstig, schnell und nachvollziehbar, das LLM ergänzt nur.
- **Benachrichtigungs-Inbox** im Frontend (Roadmap-Punkt „Notifications“). Die Events existieren, es fehlt die Oberfläche.
- **Outbound-Webhooks** für Freigabe- und Statusereignisse (Roadmap Phase 4).

**Technisch und Frontend**

- **Befehlspalette (⌘K / Strg+K)** für Navigation und Aktionen. Passt zur Arbeit mit vielen Work Items.
- **Mehrfaktor-Anmeldung (TOTP)** für Admin- und Auditor-Konten. Ergänzt das Login-Rate-Limit.
- **Observability**: Micrometer-Metriken für LLM-Latenz und Fehler, Tracing mit OpenTelemetry. Die Actuator-Basis ist vorhanden.
- **Typisierte Problem-Details im Frontend**: Fehlerfelder aus `fields` direkt an Formularfelder binden, statt pro Seite zu parsen.
- **i18n-Vorbereitung**: Texte sind durchgehend deutsch hart codiert. Für ein späteres Englisch sinnvoll, aber kein akuter Bedarf.
- **Routen-Lazy-Loading** ist umgesetzt. Nächster Schritt: Bundle-Budget in CI (Warnung bei Hauptbundle über 500 kB).

## 5. Nächste Schritte (Reihenfolge)

1. ~~Login-Rate-Limit und Auto-Approve-Default (Befunde 1 und 2)~~ erledigt. Befunde 3 bis 9 folgen in Sitzung 3.
2. ~~Fehlerbehandlung~~ erledigt in Sitzung 3 und 4 (`any` weg, Feldfehler gefixt, Lint 0). Offen: Ladefehler im `ProjectProvider` sichtbar machen.
3. ~~Backend-Feldinjektion und `writeProblem`~~ erledigt bzw. Fehlalarm (Sitzung 3). Maven-Enforcer ergänzt.
4. ~~CSP im nginx~~ erledigt (Sitzung 3). Offen: Renovate, Audit-Job in CI.
5. Major-Updates einzeln: TypeScript 7, Anthropic SDK 3, Flyway 13 (mit Boot), Java 25 Evaluation.
6. Feature-Ideen nach Priorität mit Spec (`spec-architect`) einplanen.

## Re-Audit und Umsetzungen (2026-10-24)

- **Behoben:** Fehler beim Laden der Projekte wurden im `ProjectProvider` still geschluckt. Projektumschalter zeigt jetzt einen verständlichen Fehler und erlaubt Retry; erfolgreiche Wiederholung entfernt den Fehler. Regressionstest: `frontend/src/app/ProjectProvider.test.tsx`.
- **Behoben:** Frontend-Paket stand auf Version `0.0.0`; jetzt auf `0.1.0` synchron zum Backend-Artefakt.
- **Aktualisiert:** Spring Boot `4.1.1` auf `4.1.2` (stabiles Patchrelease). Spring AI `2.0.1`, Spring Modulith `2.1.1` und springdoc `3.1.1` waren laut verfügbarer Maven-/Spring-Metadaten am Prüftag bereits stabil aktuell.
- **Automatisiert:** `.github/dependabot.yml` prüft npm, Maven, Docker und GitHub Actions wöchentlich. CI führt `npm audit --audit-level=high` aus.
- **Dependency-Befund:** `npm audit --omit=dev` fand 0 Schwachstellen; bei der Installation der geprüften Frontend-Pakete meldete npm ebenfalls 0 Schwachstellen.
- **Zurückgestellt:** TypeScript 7.0.2 und `@types/node` 26.6.5. Der aktuelle `openapi-typescript 7.13.0` peer-beschränkt TypeScript auf `^5.x`; Node-Typen 26 passen nicht zur Node-24-Container-Runtime. Kein Peer-Konflikt wird als erfolgreiches Update ausgegeben.
- **Frontend-Befund:** 51 bestehende Tests liefen; dabei zeigte sich ein Test, der pauschal den ersten Alert annahm. Er ist jetzt auf die konkrete Logout-Meldung ausgerichtet, weil mehrere unabhängige Fehlerzustände gleichzeitig sichtbar sein dürfen.
- **Backend-Befund nach Boot-Update:** `mvn verify` ist grün. Spring Data hatte eine Warnung ausgegeben, weil `/api/audit` `PageImpl` direkt als JSON serialisierte; die Antwort ist inzwischen auf `AuditPageResponse` umgestellt.
- **Audit-Paginierung, behoben in Sitzung 7:** `/api/audit` liefert jetzt einen expliziten `AuditPageResponse`; `pageable` und `sort` des Spring-Implementierungsdetails sind nicht Teil der Antwort. Controller-Test und Frontend-OpenAPI-Typ sind aktualisiert; gezielter Integrationstest grün (4 Tests).
- Mockito-Warnung behoben: Surefire lädt den Mockito-Agenten explizit; `mvn verify` mit 679 Tests erfolgreich.
- ~~**Login-Rate-Limit läuft pro Backend-Prozess**~~ **behoben in Sitzung 7:** PostgreSQL-Upsert teilt Zähler atomar zwischen Instanzen; Cleanup entfernt abgelaufene Einträge.
- Playwright mocked weiterhin API-Endpunkte; ergänzend besteht jetzt ein echter Compose-Smoke. Maven-CVE-Prüfung läuft separat.
- **Plan:** Doing und nächste fachliche/technische Wellen mit Abnahmekriterien stehen in [`2026-10-24-speclab-audit-naechste-welle.md`](superpowers/plans/2026-10-24-speclab-audit-naechste-welle.md).

## Nachtrag 2026-10-24: aktuelle Findings und CI-Gates

- Compose-Live-Smoke deckt jetzt den realen Frontend-Proxy, PostgreSQL, Anmeldung, CSRF und Projektanlage ab. Dabei wurde behoben, dass `docker-compose.yml` Bootstrap-Admin-Variablen nicht an das Backend durchreichte.
- Dependabot aktualisiert npm, Maven, Docker und Actions wöchentlich; `npm audit --audit-level=high` und Trivy für Maven-Abhängigkeiten (High/Critical) laufen in getrennten CI-Jobs.
- OWASP Dependency-Check war im Erstlauf ohne NVD-Key durch HTTP 429 nicht belastbar ausführbar. Der Backend-CI-Gate verwendet deshalb Trivy mit der GitHub Advisory Database für Maven; Details im Plan und in `docs/08-operations.md`.
- Mockito wird beim Testlauf explizit als Java-Agent geladen; Backend `mvn verify` besteht mit 679 Tests.
- Die priorisierten Produktideen stehen im Umsetzungsplan unter `docs/superpowers/plans/2026-10-24-speclab-audit-naechste-welle.md`.
