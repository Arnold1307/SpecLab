# Projekt-Repo-Anbindung Implementation Plan

> **For agentic workers:** Steps use checkbox (`- [ ]`) syntax for tracking. Execution: inline in this session (native), one task at a time, each task ends with its own test run.

**Goal:** Jedes Projekt, das neu angelegt wird, ist mit einem GitLab-Repo verknüpft. „Frag den Code“ sucht im Repo des Projekts statt in der Demo-Datenbasis.

**Architecture:** Zugangsdaten (`repo.base-url`, `repo.token`) liegen in den Einstellungen (`app_settings`, Token verschlüsselt). Das Projekt speichert `repo_path` und `repo_default_branch`. Eine neue Schnittstelle `CodeSearch` im Modul `integration` spricht die GitLab-API an; der Adapter `GitLabCodeSearch` implementiert sie. „Frag den Code“ löst über Spec → WorkItem → Projekt das Repo auf.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring `RestClient`, Spring Modulith, Flyway, PostgreSQL (Testcontainers), JUnit 5, MockMvc, `MockRestServiceServer`; React 19, TypeScript, Vitest.

**Spec:** `docs/superpowers/specs/2026-10-18-speclab-projekt-repo-design.md`

## Global Constraints

- Migrationsnummer: `V15__project_repo.sql` (V14 ist bereits belegt von `V14__knowledge.sql`).
- Zugriff auf GitLab nur serverseitig. Das Token erscheint in keiner API-Antwort, keinem Log und keiner Fehlermeldung.
- Einstellungs-Schlüssel: `repo.base-url` (Klartext), `repo.token` (Secret).
- Modul-Grenzen: `project` und `workshop` greifen auf `integration` nur über die Schnittstelle `CodeSearch` (Paket-Wurzel `de.acme.speclab.integration`) zu.
- Keine Commits in dieser Umsetzung, außer du bittest darum. Der Tree enthält fremde uncommittete Arbeit (Wissensbasis, Einstellungen).

## Review Focus

- Repo-Pfad mit URL statt Pfad (`https://gitlab…/gruppe/app`) → 400 mit verständlicher Meldung, nicht Speichern.
- Repo-Pfad mit Unterpfad (`gruppe/unter/app`) → `/` wird in der API-URL als `%2F` kodiert, sonst 404.
- Token ungültig oder ohne Rechte (401/403) → Projekt wird nicht angelegt, Meldung ohne Token-Inhalt.
- GitLab nicht erreichbar oder Timeout → Anlegen schlägt mit 502 fehl, kein halbes Projekt in der Datenbank.
- Altes Projekt ohne Repo (`repo_path` NULL) → „Frag den Code“ liefert Hinweis „Kein Repo verknüpft“, kein Fehler.

## Task 1: Migration und Projekt-Entität

**Files:**
- Create: `backend/src/main/resources/db/migration/V15__project_repo.sql`
- Modify: `backend/src/main/java/de/acme/speclab/project/domain/Project.java`
- Test: `backend/src/test/java/de/acme/speclab/project/ProjectRepoColumnsTest.java`

**Interfaces:**
- Produces: `Project.getRepoPath()` (String, nullable), `Project.getRepoDefaultBranch()` (String, nullable), `Project.linkRepo(String repoPath, String defaultBranch)` (setzt beides und `updatedAt`).

- [ ] **Step 1: Failing test** — `@DataJpaTest`-artiger Test (Testcontainers): Projekt speichern, `linkRepo("gruppe/app", "main")`, neu laden, erwarte `getRepoPath()` == `"gruppe/app"` und `getRepoDefaultBranch()` == `"main"`. Zusätzlich: Projekt ohne Repo laden → beide Felder `null`.
- [ ] **Step 2: Run** `./backend/mvnw test -Dtest=ProjectRepoColumnsTest` → FAIL (Spalten/Methoden fehlen).
- [ ] **Step 3: Implement**
  - SQL: `ALTER TABLE project ADD COLUMN repo_path varchar(255); ALTER TABLE project ADD COLUMN repo_default_branch varchar(128);` (beide nullable; bestehende Zeile `DEFAULT` bleibt ohne Repo).
  - Entität: zwei `@Column`-Felder, Getter, `linkRepo`.
- [ ] **Step 4: Run** Test → PASS. Dann `./backend/mvnw test -Dtest=SchemaTest+ProductionFlywayMigrationTest` → PASS (Schema-Validierung).

## Task 2: Einstellungen für Repo-Zugang

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/settings/api/SettingsController.java` (Map `KNOWN`)
- Test: `backend/src/test/java/de/acme/speclab/settings/api/SettingsApiTest.java`

**Interfaces:**
- Consumes: `SettingsService.value(String key)`, `SettingsService.put(key, value, secret)`.
- Produces: `KNOWN` enthält `"repo.base-url" → false` und `"repo.token" → true`.

- [ ] **Step 1: Failing test** — `PUT /api/admin/settings/repo.token` mit Body `{"value":"glpat-geheim"}` als Admin → 204. `GET /api/admin/settings` liefert für `repo.token` `secret=true, maskedValue="gesetzt"` und enthält den String `glpat-geheim` nirgends.
- [ ] **Step 2: Run** `./backend/mvnw test -Dtest=SettingsApiTest` → FAIL (400 Unbekannte Einstellung).
- [ ] **Step 3: Implement** — zwei Einträge in `KNOWN`.
- [ ] **Step 4: Run** → PASS.

## Task 3: GitLab-Schnittstelle und Adapter

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/integration/CodeSearch.java`
- Create: `backend/src/main/java/de/acme/speclab/integration/infrastructure/GitLabCodeSearch.java`
- Test: `backend/src/test/java/de/acme/speclab/integration/GitLabCodeSearchTest.java`

**Interfaces:**
- Produces (CodeSearch):
  - `Optional<String> defaultBranch(String repoPath)` — leer, wenn Repo nicht existiert oder Token keinen Zugriff hat; wirft `RepoUnavailableException` bei Netzwerkfehler/Timeout/nicht konfigurierter Verbindung.
  - `Map<String, String> search(String repoPath, String branch, String query)` — Schlüssel `Pfad:Lstartline`, Wert der Snippet-Text (Feld `data` aus GitLab).
- Produces: `RepoUnavailableException extends RuntimeException` im gleichen Paket.

**Implementation notes:**
- Basis-URL und Token über `SettingsService.value("repo.base-url")` bzw. `value("repo.token")` holen. Fehlt eines, `RepoUnavailableException("Repo-Anbindung nicht konfiguriert")`.
- Projekt-ID in URL: `URLEncoder.encode(repoPath, UTF_8)` (ergibt `%2F`).
- `defaultBranch`: `GET {base}/api/v4/projects/{id}`, Header `PRIVATE-TOKEN`, Feld `default_branch`. 404/403 → `Optional.empty()`.
- `search`: `GET {base}/api/v4/projects/{id}/search?scope=blobs&ref={branch}&search={query}`, Feld-Mapping über `List<Map>`: `path`, `startline`, `data`.
- Verbindungs-/Timeout-Fehler → `RepoUnavailableException`. Token nie in Exception-Message.

- [ ] **Step 1: Failing tests** mit `MockRestServiceServer`:
  - `defaultBranch("gruppe/unter/app")` erwartet Request-URL mit `gruppe%2Funter%2Fapp` und Header `PRIVATE-TOKEN: glpat-test` → liefert `"main"`.
  - Antwort 404 → `Optional.empty()`.
  - `search` mit einem Treffer `{path:"Payment.java", startline:12, data:"class Payment"}` → Map `{"Payment.java:L12": "class Payment"}`.
  - Verbindungsfehler (`server.expect(...).andRespond(withServerError())` bzw. Exception im Client) → `RepoUnavailableException`, und die Exception-Message enthält nicht `glpat-test`.
- [ ] **Step 2: Run** `./backend/mvnw test -Dtest=GitLabCodeSearchTest` → FAIL.
- [ ] **Step 3: Implement** Interface und Adapter; `@Component`, Konstruktor mit `RestClient.Builder` und `SettingsService`.
- [ ] **Step 4: Run** → PASS.

## Task 4: Projekt-Anlage mit Pflicht-Repo

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/project/application/ProjectService.java` (`createProject`)
- Modify: `backend/src/main/java/de/acme/speclab/project/api/ProjectController.java` (`CreateProjectRequest`, `ProjectView`, `ProjectDetailView`)
- Test: `backend/src/test/java/de/acme/speclab/project/ProjectRepoCreationTest.java`

**Interfaces:**
- Consumes: `CodeSearch.defaultBranch(String)`, `RepoUnavailableException`.
- Changes: `ProjectService.createProject(String key, String name, String description, String defaultWorkflowTemplate, String repoPath, String repoDefaultBranch, String creatorPersonaId)`. `repoPath` Pflicht.
- Changes: `CreateProjectRequest(String key, String name, String description, String defaultWorkflowTemplate, String repoPath, String repoDefaultBranch)`.
- Changes: `ProjectView` und `ProjectDetailView` bekommen `String repoPath, String repoDefaultBranch`.

**Rules (in `createProject`, vor dem Speichern):**
1. `repoPath` leer → `DomainRuleViolation("Repo-Pfad ist Pflicht")`.
2. `repoPath` enthält `://` oder beginnt mit `http` → `DomainRuleViolation("Bitte nur den Projektpfad angeben, z. B. gruppe/app – keine URL")`.
3. `repoPath` trimmen, führende/abschließende `/` entfernen.
4. `codeSearch.defaultBranch(repoPath)` → leer → `DomainRuleViolation("Repo '…' nicht gefunden oder kein Zugriff")`. `RepoUnavailableException` → unverändert weiterwerfen (Controller mappt auf 502).
5. Branch: `repoDefaultBranch` falls gesetzt, sonst der Wert aus GitLab.
6. Projekt wird mit `linkRepo(...)` gespeichert.

- [ ] **Step 1: Failing tests** (Mock `CodeSearch` per `@MockitoBean`):
  - Ohne `repoPath` → `DomainRuleViolation`.
  - Mit URL `https://gitlab.acme.internal/gruppe/app` → `DomainRuleViolation`, kein Projekt gespeichert.
  - `defaultBranch` liefert `Optional.empty()` → `DomainRuleViolation`.
  - `defaultBranch` wirft `RepoUnavailableException` → Exception propagiert, kein Projekt in der Datenbank (Transaktion).
  - Gültig: `"/gruppe/app/"` → gespeichert als `gruppe/app`, Branch `main`.
  - API: `POST /api/projects` ohne `repoPath` → 400; mit `RepoUnavailableException` → 502.
- [ ] **Step 2: Run** `./backend/mvnw test -Dtest=ProjectRepoCreationTest` → FAIL.
- [ ] **Step 3: Implement** die Regeln oben. Controller: `RepoUnavailableException` über `@ExceptionHandler` auf `ResponseStatusException(BAD_GATEWAY, "Repo-Anbindung nicht erreichbar")` mappen. Bestehende Aufrufer von `createProject` (Tests, Seeds) auf neue Signatur anpassen; `grep -rn "createProject(" backend/src` prüfen.
- [ ] **Step 4: Run** `./backend/mvnw test -Dtest=ProjectRepoCreationTest+ProjectApiTest` → PASS.

## Task 5: „Frag den Code“ nutzt das Repo des Projekts

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/project/application/ProjectService.java` (Lookup)
- Modify: `backend/src/main/java/de/acme/speclab/project/Projects.java` (Schnittstelle)
- Create: `backend/src/main/java/de/acme/speclab/project/ProjectRepoLink.java` (Record `ProjectRepoLink(String repoPath, String defaultBranch)`)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/AskTheCodeService.java`
- Modify: `backend/src/main/java/de/acme/speclab/workshop/api/AskTheCodeController.java` (falls nötig)
- Test: `backend/src/test/java/de/acme/speclab/workshop/AskTheCodeRepoTest.java`

**Interfaces:**
- Produces (Projects): `Optional<ProjectRepoLink> repoLinkOf(UUID projectId)` — leer, wenn Projekt fehlt oder `repo_path` NULL.
- Consumes: `SpecVersionRepository.findById(...)` → `getWorkItemId()`; `WorkItemRepository.findById(...)` → `getProjectId()`; `CodeSearch.search(...)`.

**Ablauf in `AskTheCodeService.ask(...)`:**
1. Spec laden, WorkItem laden, `projectId` ermitteln.
2. `scriptedMode()` → bisheriger Pfad `codeRepo.searchCodebase(question)` (Demo, unverändert). Die Demo-Tests bleiben grün.
3. Sonst: `repoLinkOf(projectId)`. Leer → Antwort ohne Suche mit Text „Für dieses Projekt ist kein Repo verknüpft.“ und leeren Quellen. Vorhanden → `codeSearch.search(repoPath, branch, question)`.
4. `RepoUnavailableException` → Antwort mit Hinweis „Repo gerade nicht erreichbar“ statt Absturz; Log ohne Token.
5. Die bisherige `AskCodeLog`-Speicherung bleibt unverändert.

- [ ] **Step 1: Failing tests** (`@MockitoBean CodeSearch`, `@MockitoBean LlmGateway` mit `status()` nicht-scripted):
  - Projekt mit Repo `gruppe/app`, Mock liefert `{"Payment.java:L12": "…"}` → Antwort-Quellen enthalten `Payment.java:L12`, `search` mit `("gruppe/app", "main", frage)` aufgerufen.
  - Projekt ohne Repo (Default-Projekt) → kein Aufruf von `search`, Antwort enthält „kein Repo verknüpft“.
  - `search` wirft `RepoUnavailableException` → Antwort mit „nicht erreichbar“, HTTP 200, Log gespeichert.
  - Scripted-Modus → Demo-Antwort wie bisher (bestehende Tests `AskTheCodeServiceTest` bleiben grün).
- [ ] **Step 2: Run** `./backend/mvnw test -Dtest=AskTheCodeRepoTest` → FAIL.
- [ ] **Step 3: Implement** Lookup und Ablauf oben. Modulgrenze: `workshop` nutzt `Projects` und `CodeSearch` (beide exponiert), keine internen Repositories von `project`.
- [ ] **Step 4: Run** `./backend/mvnw test -Dtest=AskTheCodeRepoTest+AskTheCodeServiceTest+ModularityTest` → PASS.

## Task 6: Frontend — Pflichtfeld Repo und Anzeige

**Files:**
- Modify: `frontend/src/api/projectApi.ts` (`createProject`-Body, `ProjectView`-Typ)
- Modify: `frontend/src/pages/ProjectsPage.tsx` (Formular, Validierung, Anzeige)
- Modify: `frontend/src/pages/AskCodePage.tsx` (Hinweis bei fehlendem Repo, falls die Antwort `sources` leer und `answer` den Hinweis enthält — Anzeige unverändert, nur Text sichtbar)
- Test: `frontend/src/pages/ProjectsPage.test.tsx` (anlegen, falls nicht vorhanden)

**Interfaces:**
- `createProject(body: { key; name; description?; defaultWorkflowTemplate; repoPath: string; repoDefaultBranch?: string })`.
- `ProjectView` ergänzt um `repoPath: string | null; repoDefaultBranch: string | null`.

**Regeln im Formular:**
- Feld `proj-repo`, Label „Repo (GitLab-Pfad, z. B. gruppe/app)“, `required`.
- Eingabe mit `://` → Fehlertext „Bitte nur den Projektpfad angeben, keine URL“, Button deaktiviert.
- Feld `proj-branch`, Label „Standard-Branch“, Vorbelegung `main`.
- Projektliste zeigt `Repo: <repoPath>` oder „Kein Repo verknüpft“.

- [ ] **Step 1: Failing test** (Vitest + Testing Library): Formular mit URL im Repo-Feld → Submit-Button disabled und Fehlertext sichtbar. Gültiger Pfad → `createProject` wird mit `repoPath: "gruppe/app"` aufgerufen.
- [ ] **Step 2: Run** `cd frontend && npm run test -- ProjectsPage` → FAIL.
- [ ] **Step 3: Implement** Felder, Validierung, Anzeige. Typen über `npm run api:gen` nicht nötig (`projectApi.ts` ist handgeschrieben).
- [ ] **Step 4: Run** `npm run test -- ProjectsPage` → PASS, dann `npm run lint` und `npm run build` → beide ohne Fehler.

## Task 7: Gesamtprüfung

- [ ] **Step 1:** `./backend/mvnw verify` → BUILD SUCCESS (inkl. `ModularityTest`, Schema-Tests, Architektur).
- [ ] **Step 2:** `cd frontend && npm run lint && npm run test && npm run build` → alle grün.
- [ ] **Step 3:** Ausgabe der Läufe wörtlich berichten. Keine Erfolgsmeldung ohne grüne Ausgabe.
- [ ] **Step 4:** Manuell im Demo-Profil prüfen: „Frag den Code“ liefert weiterhin die Demo-Antwort (Profil `demo` setzt Scripted-AI, dann greift der Demo-Pfad aus Task 5).

## Abweichungen vom Design-Dokument

- **Demo-Seed entfällt:** Der Demo-Pfad der Suche ignoriert den Repo-Pfad. Ein Seed `proj/app` wäre ohne Wirkung. Das Default-Projekt bleibt ohne Repo (Entscheidung 5 des Designs).
- **Suchpfad:** Die Suche wird über Spec → WorkItem → Projekt aufgelöst, nicht über einen Projekt-Parameter im Request. Der Endpunkt `/api/specs/{id}/ask-code` bleibt unverändert.
