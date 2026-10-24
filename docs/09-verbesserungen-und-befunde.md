# Verbesserungen und Befunde (Stand 2026-10-24)

Ergebnis eines Ist-Checks über Backend, Frontend, Betrieb und Abhängigkeiten. Die Umsetzung der Punkte, die in diesem Lauf erledigt wurden, steht im Plan [`docs/superpowers/plans/2026-10-24-speclab-modernisierung-verbesserungen.md`](superpowers/plans/2026-10-24-speclab-modernisierung-verbesserungen.md).

## 1. Was in diesem Lauf geändert wurde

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

## 2. Abhängigkeiten: Stand und offene Majors

| Komponente | Version jetzt | Neueste stabile | Bewertung |
|---|---|---|---|
| Java | 21 (Corretto/Temurin) | 25 LTS | Evaluieren: Spring Boot 4.1 unterstützt Java 25. Eigener Task, nicht in diesem Lauf. |
| Spring Boot | 4.1.1 | 4.1.x (4.2 nur RC) | Aktuell. Bei 4.2-GA umstellen. |
| Spring AI | 2.0.1 | 2.1.0 nur RC | Nicht übernommen. |
| Spring Modulith | 2.1.1 | — | Aktuell. |
| Anthropic Java SDK | 2.52.0 (explizit gepinnt) | 3.3.0 | **Major offen.** Gepinnt, weil Spring AI darauf läuft. Umstellung nur mit vollem Backend-Testlauf. |
| Flyway | 12.4 (von Boot verwaltet) | 13.11 | Major offen, folgt dem Boot-Update. |
| PostgreSQL JDBC | 42.7.13 (von Boot verwaltet) | 42.7.14 | Kleines Update, folgt dem Boot-Update. |
| TypeScript | 5.9.3 | 7.0.2 | **Major offen.** TS 7 ist der native Port; eigener Task mit `tsc -b`-Lauf. |
| `@types/node` | 24.19 | 26.6 | Bewusst bei 24, passend zur Node-24-Runtime. |
| React / React DOM | 19.3.1 | 19.3.1 | Aktuell. |
| Vite / Vitest / oxlint | 8.3.5 / 5.0.5 / 1.89 | gleich | Aktuell. |
| Node (Container) | 24 LTS | 24 LTS | Aktuell. |
| nginx / postgres Image | 1.27 / 17 | neuere Tags vorhanden | Prüfen. Postgres-Major braucht Dump/Restore-Anleitung. |

## 3. Befunde (priorisiert)

### Hoch

1. ~~**Kein Login-Schutz gegen Brute-Force.**~~ **behoben** (Sitzung 2): `LoginThrottle` sperrt Client-IP plus Benutzername nach 5 Fehlversuchen in 15 Minuten für 15 Minuten (`429`, `Retry-After`, Audit `THROTTLED`). Tests: `LoginThrottleTest`, `AuthApiTest`. Nginx setzt `X-Forwarded-For`, damit die Sperre pro Client wirkt. Zähler liegen im Speicher, Details in [08-operations](08-operations.md#login-sperre).
2. ~~**`workflow.auto-approve: true` ist Standard**~~ **behoben** (Sitzung 2): Standard ist `false`, Umschalten über `SPECLAB_WORKFLOW_AUTO_APPROVE`. `ReviewFlowTest` setzt den Wert nun explizit auf `true`.
3. ~~**Verschluckte Fehler in der Workflow-Abfrage**~~ **behoben** (Sitzung 3): `WorkflowQueryService` fängt nur noch `NotFoundException` (Work Item fehlt, Karte ohne Schlüssel anzeigen), alle anderen Laufzeitfehler werden mit `log.warn` und Work-Item- und Instanz-ID geloggt. Die Liste bricht nicht ab.
4. ~~`cn` aus Fremdpaket~~ **behoben in diesem Lauf** (Tailwind-Konflikte wurden nicht aufgelöst).
5. ~~Externe Schrift von Google~~ **behoben in diesem Lauf** (DSGVO: IP-Weitergabe beim Seitenaufruf).

### Mittel

6. ~~**`@Autowired`-Feldinjektion**~~ **Fehlalarm, korrigiert** (Sitzung 3): `ApiTokenService` und `ProjectService` nutzen Konstruktor-Injection, `@Autowired` steht am primären Konstruktor, weil zusätzlich ein Konstruktor für Tests existiert. `LocalRepoAdapter` hat das `@Autowired` nur in einem Text-Fixture (Stub-Code als String), nicht im Produktionscode. Keine Änderung nötig.
7. ~~**`SecurityConfig.writeProblem` baut JSON per String-Konkatenation**~~ **behoben** (Sitzung 3): Serialisierung über Jackson (`JsonMapper`, Record `ProblemBody`), Anführungszeichen im Text können das JSON nicht mehr brechen.
8. ~~**Keine Content-Security-Policy**~~ **behoben** (Sitzung 3): CSP im `nginx.conf` mit `script-src 'self'`, `style-src 'self' 'unsafe-inline'` (React-Inline-Styles), `connect-src 'self'`, `frame-ancestors 'self'` und weiteren Direktiven. Geprüft: nginx-Container aus dem Build, Header gesetzt, Playwright-Suite 10/10 gegen den Container. Die Suite prüft keine CSP-Verletzungen in der Konsole gezielt.
9. ~~**Maven-Enforcer fehlt**~~ **behoben** (Sitzung 3): `maven-enforcer-plugin` 3.6.1 erzwingt Java `[21,)` und Maven `[3.9.0,)`.
10. **Modell-ID `claude-sonnet-5`** in `application.yml`. Prüfen, ob der Modellkatalog die aktuelle Sonnet-Generation (5.5) als Standard führen soll. Der Katalog ist admin-beschränkt, daher unkritisch, aber veraltet.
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
- **Audit in CI fehlt.** `npm audit --omit=dev` und ein Maven-Scan (OWASP Dependency-Check) als zusätzlicher Job.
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
