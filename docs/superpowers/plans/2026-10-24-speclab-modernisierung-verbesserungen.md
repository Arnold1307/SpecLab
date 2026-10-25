# Modernisierung & Verbesserungen Implementation Plan

> **For agentic workers:** Steps use checkbox (`- [ ]`) syntax for tracking. Status markers: `[x]` erledigt in diesem Lauf, `[ ]` offen.

**Goal:** Abhängigkeiten auf den aktuellen Stand bringen, die im Ist-Check gefundenen technischen und UX-Probleme im Frontend beheben, Befunde und Feature-Ideen dokumentieren und Tests für die Änderungen ergänzen.

**Architecture:** Kein Architekturumbau. Änderungen sind lokal: npm-Abhängigkeiten, Frontend-Utilities und Routing, Dockerfiles und ein Backend-Dependency-Update. Offene Themen (Major-Umstellungen, Login-Throttling) bleiben als eigene Tasks dokumentiert.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring AI 2.0.1, React 19, Vite 8, Vitest 5, Tailwind 4, oxlint, Playwright.

> Historischer Plan und damaliger Versionsstand vom 2026-10-24. Für den aktuellen Stand gilt der [Wartungsplan vom 2026-10-25](./2026-10-25-speclab-qualitaet-und-wartung.md).

**Spec:** Kein eigenes Design-Dokument. Ist-Analyse: `docs/09-verbesserungen-und-befunde.md`.

## Global Constraints

- Verifikation vor jedem Abschluss: `npm run lint`, `npm run build`, `npm run test` im `frontend/`; `./mvnw verify` im `backend/`.
- Keine Schema-Änderung, keine Migration in diesem Lauf (Flyway-Historie bleibt unangetastet).
- Keine Änderung am Verhalten der API.

## Review Focus

- Tailwind-Klassenkonflikte: `cn()` muss konfligierende Klassen auflösen (sonst fällt das Styling von Varianten still aus). Test in Task B1.
- Schriftart: keine Requests an Drittanbieter (Google Fonts) beim Seitenaufruf. Test in Task B3.
- Lazy Routing: jede Route muss nach dem Umbau weiterhin rendern. Bestehende Vitest-/Playwright-Tests decken das ab.
- Dependency-Majors (TypeScript 7, Anthropic-SDK 3, Flyway 13, Spring Boot 4.2): nicht blind übernehmen, sondern als eigener Task mit Compile- und Test-Nachweis.

---

## Phase A — Dependencies (Ist-Stand, 2026-10-24)

### Task A1: npm-Patch- und Minor-Updates + Audit-Fixes
- [x] `npm update` innerhalb der bestehenden Ranges
- [x] `npm audit fix` (undici, zod via shadcn)
- [ ] Major-Updates offen: `typescript` 5.9 → 7.0 (native Port, eigene Prüfung), `@types/node` 24 → 26 (Runtime ist Node 24 LTS, daher bewusst beim 24er-Typ), `lucide-react` und `react-router` bleiben auf dem neuesten Minor.
- Verifikation: `npm run lint && npm run build && npm run test` grün.

### Task A2: Ungenutzte und falsch gewählte Pakete entfernen
- [x] `cn` (npm, Fremdpaket) entfernt, siehe Task B1
- [x] `@dnd-kit/sortable`, `@dnd-kit/utilities` entfernt (nirgends importiert)
- [x] `@fontsource-variable/geist` entfernt, durch `@fontsource-variable/inter` ersetzt (siehe B3)
- [x] `shadcn` (CLI) von `dependencies` nach `devDependencies`
- [x] `clsx` und `tailwind-merge` explizit aufgenommen

### Task A3: Backend-Abhängigkeiten
- [x] `springdoc-openapi-starter-webmvc-api` 3.0.0 → 3.1.1
- [ ] `postgresql` 42.7.13 → 42.7.14: von Spring Boot 4.1.1 verwaltet, daher nicht separat gepinnt. Folgt dem Boot-Update.
- [ ] Offen, Major: `anthropic-java-client-okhttp` 2.52 → 3.3.0. Wird nicht umgestellt, weil die Spring-AI-Anbindung darauf getestet ist; eigener Task mit Testlauf nötig.
- [ ] Offen, Major: `flyway` 12.4 → 13.11 (von Spring Boot 4.1.1 verwaltet). Erst mit Boot-Update.
- [ ] Offen: Spring Boot 4.2 und Spring AI 2.1 sind nur als RC verfügbar. Nicht übernehmen.

### Task A4: Container-Basisimages
- [x] `frontend/Dockerfile`: `node:22-alpine` → `node:24-alpine` (Node 24 ist LTS, CI nutzt `lts/*`)
- [ ] Offen: `nginx:1.27-alpine` und `postgres:17-alpine` auf neuere Tags prüfen. Postgres-Major-Update braucht eine Dump-/Restore-Anleitung in `docs/08-operations.md`.

---

## Phase B — Frontend

### Task B1: `cn` korrekt implementieren
**Files:** Modify `frontend/src/lib/utils.ts`, `frontend/src/components/ui/*.tsx` (18 Dateien), Test `frontend/src/lib/utils.test.ts`
- [x] Test: `cn('p-2 p-4', false, 'text-sm')` ergibt `p-4 text-sm` (twMerge löst den Konflikt auf)
- [x] `cn` = `twMerge(clsx(inputs))`
- [x] Import in den UI-Komponenten von `"cn"` auf `"@/lib/utils"` umgestellt

### Task B2: Routen lazy laden
**Files:** Modify `frontend/src/app/router.tsx`
- [x] Alle Seiten über `lazy: () => import(...).then((m) => ({ Component: m.default }))` geladen (React Router `lazy`-Routen)
- [x] Ziel: Hauptbundle unter 500 kB (Build-Warnung entfällt)

### Task B3: Schrift selbst hosten
**Files:** Modify `frontend/index.html`, `frontend/src/main.tsx`, `frontend/package.json`
- [x] Google-Fonts-`<link>` entfernt (DSGVO: keine IP-Weitergabe an Google beim Seitenaufruf)
- [x] `@fontsource-variable/inter` in `main.tsx` importiert (passt zu `--font-sans: "Inter"`)

### Task B4: Befunde aus dem Ist-Check (Sitzungen 3 und 4)
- [x] `catch (err: any)` in 12+ Dateien durch `unknown` + `instanceof ApiError` ersetzen (`ProjectsPage`, `KnowledgePage`, `ApprovalModal`, `TemplateSelector`, API-Helfer `knowledgeApi`, `projectApi`, `ssoApi`, `tokenApi`).
- [x] 5 Stellen mit `setState` in `useEffect` (react-hooks-Warnung `set-state-in-effect`): `ProjectProvider`, `AdminSettingsPage`, `TokensPage`, `ProjectsPage`, `KnowledgePage`. Ableitung im Render bzw. Event-Handler.
- [x] `only-export-components`-Warnungen (`PersonaProvider`, `ProjectProvider`, `button`, `badge`, `tabs`, `StagePath`, `WorkflowBoardCard`): Konstanten/Hooks in eigene Dateien.
- [ ] Offen: `KnowledgePage.tsx` (622 Zeilen) und `ProjectsPage.tsx` (488 Zeilen) in Unterkomponenten aufteilen.

---

## Phase C — Backend (Befunde, nicht umgesetzt in diesem Lauf)

- [x] **Login-Throttling** (`LoginThrottle`): Sperre nach 5 Fehlversuchen in 15 Min., 15 Min. Sperre, pro Client-IP plus Benutzername. Nginx setzt `X-Forwarded-For`, Backend nutzt `forward-headers-strategy: framework`. Tests: `LoginThrottleTest` (7), `AuthApiTest` (3 neu).
- [x] `@Autowired`-Feldinjektion: Fehlalarm. Alle Services nutzen Konstruktor-Injection; das `LocalRepoAdapter`-Vorkommen ist ein Text-Fixture. Keine Änderung.
- [x] `catch (Exception ignored)` in `WorkflowQueryService`: nur `NotFoundException` still, übrige Fehler `log.warn` mit Work-Item- und Instanz-ID.
- [x] `SecurityConfig.writeProblem` serialisiert über Jackson (`JsonMapper`, Record `ProblemBody`).
- [x] `workflow.auto-approve` Standard auf `false`, Umschalten über `SPECLAB_WORKFLOW_AUTO_APPROVE`. `ReviewFlowTest` setzt `workflow.auto-approve=true` explizit.
- [ ] Modell-ID `claude-sonnet-5` in `application.yml`. Prüfen, ob `claude-sonnet-5-5` als Standard in den Modellkatalog aufgenommen werden soll.

---

## Phase D — Doku und Tests

- [x] `docs/09-verbesserungen-und-befunde.md`: Ist-Analyse fachlich und technisch, Feature-Ideen, Befund-Liste mit Priorität
- [x] `docs/07-roadmap.md`: Verweis auf diesen Plan
- [x] Tests: `lib/utils.test.ts` (cn), `index.html`-Test (keine externe Font-Quelle), Router-Test (Lazy-Routen laden)
- [x] Playwright-e2e lokal: 10/10 grün (`vite preview` auf 8081)
- [x] Backend `./mvnw -B -f backend/pom.xml verify` nach Dependency-Update: 669 Tests, BUILD SUCCESS

---

## Verifikation

Frontend: `npm run lint`, `npm run build`, `npm run test`.
Backend: `./mvnw -B -f backend/pom.xml verify`.
