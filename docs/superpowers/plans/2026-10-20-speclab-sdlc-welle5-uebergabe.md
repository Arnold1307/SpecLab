# SDLC Welle 5 – Ticket-Ableitung und Spec-Übergabe Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (inline, as Welle 4) to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Freigegebene Spec-Versionen werden als Tickets (lokal, mit Vorschau und idempotenter Anlage) und als Markdown-Paket plus lesendem MCP-Zugriff an Entwickler übergeben; Rückfragen erfassen Lücken, ohne freigegebene Versionen zu ändern; alle Repository-Schreibpfade entfallen.

**Architecture:** Änderungen im Modul `spec` (Domäne, Anwendungsdienste, API, neues Unterpaket `spec.mcp`), kleine öffentliche Erweiterungen in `identity` (Wurzelpaket `ApiClientContext`) und `knowledge` (Wurzel-Interface `AcceptedKnowledge`), sowie der Ticket-Port in `integration`. Der Export ist eine reine Lesekomponente; Paket und MCP rufen dieselbe Renderer-Methode auf.

**Tech Stack:** Spring Boot 4.1.1, Java 21, Spring Modulith 2.1.1, Spring Data JPA, Flyway 11, PostgreSQL (Testcontainers), Jackson, React 19 + TypeScript + Vite + Vitest.

**Spec:** [docs/superpowers/specs/2026-10-20-speclab-sdlc-welle5-uebergabe-design.md](../specs/2026-10-20-speclab-sdlc-welle5-uebergabe-design.md)

## Global Constraints

- Migration nur `backend/src/main/resources/db/migration/V20__sdlc_welle5.sql` (nächste freie Nummer nach V19).
- Spring Modulith: `spec` spricht mit `identity`, `knowledge`, `integration`, `persona`, `project` nur über ihre öffentlichen Wurzelpakete; `ModularityTest` bleibt grün.
- Persona kommt immer aus Sitzung (`CurrentPersona`) oder API-Token (`ApiClientContext`), nie aus Request-Body, Query oder Header.
- Kein Schreibzugriff auf Repository oder Jira. Ticket-Anlage nur über `TicketSystem` (lokal).
- Export und MCP: Scope `spec:export`, Token mit Projekt, Rolle des Token-Erstellers ist `DEV` oder `QA`.
- Exportierbar sind nur Versionen mit Status `APPROVED` oder `SUPERSEDED`. `DRAFT`, `IN_REVIEW`, `ARCHIVED` ergeben 404.
- Rückfragen nur an der aktuellen Version (neueste `version_no` des Arbeitsvorgangs) mit Status `APPROVED`.
- Oberflächen-Texte auf Deutsch, Umlaute korrekt.
- Commit je Task, Commit-Trailer laut Projektregeln.

## Review Focus

- Token mit `spec:export` ohne Projekt wird beim Anlegen abgelehnt und beim Export verweigert. Test: T4 `specExportTokenWithoutProjectIsRejected`, T4 `exportWithoutProjectIsDenied`.
- Token aus einem anderen Projekt sieht eine fremde Version nicht (404, kein Inhalt). Test: T4 `exportOfOtherProjectIsNotFound`; MCP-Liste: T6 `resourcesListOnlyContainsOwnProject`.
- Der Ersteller verliert seine Rolle DEV/QA: Export wird verweigert. Test: T4 `exportDeniedAfterRoleChange`.
- Wiederholung nach Abbruch zwischen Anlage und Statusspeicherung legt kein zweites Ticket an. Test: T8 `pendingRowWithExistingMarkerReusesTicket`.
- Ticket-Titel aus einer Anforderung mit Zeilenumbruch bleibt einzeilig. Test: T8 `ticketTitleIsSingleLine`.

---

### Task 1: Schema und Anforderungs-Identität

**Files:**
- Create: `backend/src/main/resources/db/migration/V20__sdlc_welle5.sql`
- Modify: `backend/src/main/java/de/acme/speclab/spec/domain/Requirement.java`
- Modify: `backend/src/main/java/de/acme/speclab/spec/domain/SpecVersion.java:56-85` (addRequirement, copyAsNext)
- Test: `backend/src/test/java/de/acme/speclab/spec/domain/RequirementKeyTest.java`

**Interfaces:**
- Consumes: Welle-4-Stand von `SpecVersion` und `Requirement`.
- Produces:
  - `Requirement#getRequirementKey(): UUID` – stabil über Versionen.
  - `Requirement#getDependsOn(): List<String>` – Schlüssel der Abhängigkeiten als Text (UUID-Strings).
  - `Requirement#setDependsOn(List<String>): void`.
  - `Requirement#keepKeyFrom(Requirement previous): void` (package-private, nur für `copyAsNext`).
  - `RequirementTicket` (Entity, Task 8) liest `requirement_ticket` aus Task 1.

- [x] **Step 1: Failing test schreiben**

`RequirementKeyTest` (JUnit 5, reine Domänenklasse, kein Spring):
- `copyAsNextKeepsRequirementKeyAndDependencies`: Version 1 mit einer Anforderung, `setDependsOn(List.of(otherKey))`, `copyAsNext()` → Schlüssel gleich, `getDependsOn()` gleich.
- `newRequirementGetsFreshKey`: zwei `addRequirement`-Aufrufe ergeben unterschiedliche, nicht-null Schlüssel.

- [x] **Step 2: Test laufen lassen, Fehlschlag prüfen**

Run: `bash -c "cd backend && ./mvnw test -Dtest=RequirementKeyTest"`
Expected: FAIL (Methoden fehlen).

- [x] **Step 3: Migration schreiben**

`V20__sdlc_welle5.sql`:
- `ALTER TABLE requirement ADD COLUMN requirement_key uuid;` dann `UPDATE requirement SET requirement_key = gen_random_uuid();` dann `ALTER COLUMN requirement_key SET NOT NULL`.
- `ALTER TABLE requirement ADD COLUMN depends_on jsonb NOT NULL DEFAULT '[]'::jsonb;`
- `CREATE TABLE requirement_ticket (requirement_key uuid PRIMARY KEY, work_item_id uuid NOT NULL, ticket_key varchar(64), marker varchar(80) NOT NULL UNIQUE, state varchar(16) NOT NULL, content_hash varchar(64) NOT NULL, title varchar(300) NOT NULL, last_spec_version_id uuid NOT NULL, updated_at timestamptz NOT NULL DEFAULT now());`
  - `state` Werte: `PENDING`, `CREATED`, `CLOSED`.
- `CREATE TABLE spec_question (id uuid PRIMARY KEY, spec_version_id uuid NOT NULL REFERENCES spec_version(id), text varchar(2000) NOT NULL, asked_by varchar(32) NOT NULL, status varchar(16) NOT NULL, answer varchar(2000), answered_by varchar(32), created_at timestamptz NOT NULL DEFAULT now(), answered_at timestamptz);`
- Prüfen: Tabellenname `requirement` und Spalte `id` laut `V1__schema.sql:96`.

- [x] **Step 4: Minimal implementieren**

- `Requirement`: Feld `@Column(name = "requirement_key") private UUID requirementKey = UUID.randomUUID();`, Feld `dependsOn` als `List<String>` mit `@Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb") @Column(name = "depends_on", columnDefinition = "jsonb")`, identisch zum Muster von `sources`.
- `keepKeyFrom(prev)`: setzt `requirementKey = prev.requirementKey`, kopiert `dependsOn`.
- `SpecVersion.copyAsNext()`: nach `addRequirement` `nr.keepKeyFrom(r)` aufrufen.

- [x] **Step 5: Test grün, Modulith prüfen**

Run: `bash -c "cd backend && ./mvnw test -Dtest='RequirementKeyTest,SchemaTest,ModularityTest'"`
Expected: PASS.

- [x] **Step 6: Commit**

```bash
git add backend/src/main/resources/db/migration/V20__sdlc_welle5.sql backend/src/main/java/de/acme/speclab/spec/domain backend/src/test/java/de/acme/speclab/spec/domain/RequirementKeyTest.java
git commit -m "feat(spec): add stable requirement key and ticket mapping schema"
```

---

### Task 2: Repository-Schreibpfade entfernen

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/integration/CodeRepository.java` (Methoden `openMergeRequest`, `merge` entfernen)
- Modify: `backend/src/main/java/de/acme/speclab/integration/infrastructure/LocalRepoAdapter.java:19-33`
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/SpecService.java` (Feld `repository`, Konstruktor, `submit`, `mergeRequestOf`)
- Modify: `backend/src/main/java/de/acme/speclab/spec/domain/SpecVersion.java:87` (`submit(String mrRef)` → `submit()`)
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/ReviewOutcomeListener.java`
- Modify: `backend/src/main/java/de/acme/speclab/spec/SpecSummary`-Aufrufer nur dort, wo `mergeRequestRef` gesetzt wird (sonst unverändert)
- Modify: `docs/08-operations.md` (Repository-Anbindung nur mit Leserechten)
- Test: `backend/src/test/java/de/acme/speclab/integration/CodeRepositoryReadOnlyTest.java`
- Adjust: `backend/src/test/java/de/acme/speclab/integration/LocalAdaptersTest.java` (MR-Teil entfernen), `backend/src/test/java/de/acme/speclab/review/ReviewFlowTest.java`, `backend/src/test/java/de/acme/speclab/spec/SpecApiTest.java` (Erwartungen auf MR-Verweis entfernen)

**Interfaces:**
- Produces: `CodeRepository` mit nur noch `listBranches()` und `searchCodebase(String)`.
- `SpecService.submit(UUID vid, boolean confirmWarnings, PersonaView who): SpecView` bleibt in der Signatur; intern kein Repository-Aufruf mehr.
- `SpecService.mergeRequestOf` entfällt.

- [x] **Step 1: Failing test**

`CodeRepositoryReadOnlyTest` (Unit, kein Spring): `CodeRepository.class.getMethods()` enthält keinen Namen `openMergeRequest` oder `merge`; `LocalRepoAdapter.class.getMethods()` ebenso. Ergänzend: `SpecService.class.getDeclaredFields()` enthält kein Feld vom Typ `CodeRepository`.

- [x] **Step 2: Fehlschlag prüfen**

Run: `bash -c "cd backend && ./mvnw test -Dtest=CodeRepositoryReadOnlyTest"`
Expected: FAIL.

- [x] **Step 3: Entfernen**

- Port und Adapter wie oben; `local_merge_request`-Tabelle bleibt (kein Schema-Drop).
- `SpecService.submit`: Zeilen mit `repository.openMergeRequest` entfernen, `v.submit()` aufrufen, `repo.save(v)`, `SpecSubmitted` publizieren.
- `SpecService`: Feld, Konstruktor-Parameter und `import` für `CodeRepository` entfernen; `mergeRequestOf` löschen.
- `ReviewOutcomeListener`: Feld und Konstruktor-Parameter `CodeRepository` entfernen; in `on(SpecApproved)` nur `specs.markApproved(...)`.
- `SpecVersion.submit()` setzt nur `status = IN_REVIEW`; Feld `mergeRequestRef` bleibt gelesen (Altdaten), wird nicht mehr geschrieben.

- [x] **Step 4: Tests anpassen und laufen lassen**

Run: `bash -c "cd backend && ./mvnw test -Dtest='CodeRepositoryReadOnlyTest,LocalAdaptersTest,ReviewFlowTest,SpecApiTest,SpecServiceTest'"`
Expected: PASS. Fehlende Konstruktor-Aufrufe in Tests mit `grep -rn "new SpecService\|new ReviewOutcomeListener"` finden und anpassen.

- [x] **Step 5: Dokumentation**

`docs/08-operations.md`: Abschnitt „Repository-Anbindung“ – Dienstkonto nur mit Leserechten; SpecLab schreibt nicht ins Repository.

- [x] **Step 6: Commit**

```bash
git add -A backend docs/08-operations.md
git commit -m "refactor(integration): remove repository write paths"
```

---

### Task 3: Rückfragen zur Spec

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/spec/domain/SpecQuestion.java` (Entity `spec_question`)
- Create: `backend/src/main/java/de/acme/speclab/spec/infrastructure/SpecQuestionRepository.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecQuestionService.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/api/SpecQuestionController.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecQuestionView.java` (record)
- Test: `backend/src/test/java/de/acme/speclab/spec/SpecQuestionApiTest.java` (SpringBootTest + MockMvc, Muster aus `SpecApiTest`)

**Interfaces:**
- Consumes: `SpecVersionRepository.findTopByWorkItemIdOrderByVersionNoDesc`, `WorkItems.getById`, `PersonaView.role()`.
- Produces:
  - `SpecQuestionView(UUID id, UUID specVersionId, String text, String askedBy, String status, String answer, String answeredBy)`.
  - `SpecQuestionService.ask(UUID vid, String text, PersonaView who): SpecQuestionView`
  - `SpecQuestionService.answer(UUID qid, String answer, PersonaView who): SpecQuestionView`
  - `SpecQuestionService.listFor(UUID vid): List<SpecQuestionView>`
- REST:
  - `GET /api/specs/{vid}/questions`
  - `POST /api/specs/{vid}/questions` Body `{ "text": string }`
  - `POST /api/spec-questions/{qid}/answer` Body `{ "answer": string }`

- [x] **Step 1: Failing tests**

- `devAsksQuestionOnApprovedCurrentVersion`: DEV stellt Frage an APPROVED aktuelle Version → 201, Status `OPEN`.
- `questionChangesNoApprovedContent`: vor und nach der Frage sind Status, Anforderungen und Szenarien der Version gleich.
- `questionOnSupersededVersionIsRejected`: Frage an ältere Version → 422 (`DomainRuleViolation`).
- `testerCannotAskQuestion`: QA → 422.
- `poAnswersOpenQuestion`: PO beantwortet → Status `ANSWERED`, `answeredBy` gesetzt.
- `answeringTwiceIsRejected`.
- `blankQuestionIsRejected`.

Run: `bash -c "cd backend && ./mvnw test -Dtest=SpecQuestionApiTest"` → FAIL.

- [x] **Step 2: Implementieren**

- Entity mit `UUID id`, `UUID specVersionId`, `String text`, `String askedBy`, `SpecQuestionStatus status` (Enum `OPEN, ANSWERED` im Entity-Paket, als String gespeichert), `String answer`, `String answeredBy`, `Instant createdAt`, `Instant answeredAt`.
- `ask`: Version laden, prüfen aktuelle Version (`findTopByWorkItemIdOrderByVersionNoDesc(...).getId()`), Status `APPROVED`, `who.role() == Role.DEV`, Text getrimmt, nicht leer, max. 2000 Zeichen. Speichern. Keine Änderung an `SpecVersion`.
- `answer`: `who.role()` in `{PO, BA}`; Status `OPEN` sonst `DomainRuleViolation`.
- Controller: `CurrentPersona.get()` liefert `PersonaView`; kein Persona-Feld aus Body.

- [x] **Step 3: Grün**

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecQuestionApiTest,SpecApiTest'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(spec): add open questions on the current approved spec version"
```

---

### Task 4: Token-Regeln und Export-Zugriff

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/identity/ApiClientContext.java` (öffentliches Wurzelpaket)
- Modify: `backend/src/main/java/de/acme/speclab/identity/application/ApiTokenService.java:53-72` (Regel für `spec:export`)
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecExportAccess.java`
- Modify: `backend/src/main/java/de/acme/speclab/identity/api/SecurityConfig.java` (nur falls nötig für `/api/export/**`; `GET /api/**` ist bereits `authenticated()`)
- Test: `backend/src/test/java/de/acme/speclab/spec/application/SpecExportAccessTest.java` (Unit mit gemockten Ports) und Ergänzung in `ApiTokenServiceTest`

**Interfaces:**
- Produces:
  - `ApiClientContext` (`public record ApiClientContext(UUID tokenId, UUID projectId, String creatorPersonaId)`) mit `static Optional<ApiClientContext> current()`. Liest `SecurityContextHolder`, liefert nur, wenn Principal ein `ApiTokenPrincipal` ist und `SCOPE_spec:export` als Authority hat.
  - `SpecExportAccess.check(UUID specVersionId, ApiClientContext client): SpecVersion` – wirft:
    - `AccessDeniedException` wenn `client` null, Projekt null, oder Ersteller-Rolle nicht DEV/QA (Rolle über `Personas.find(creatorPersonaId)`).
    - `NotFoundException` wenn Version nicht existiert, Projekt nicht passt, oder Status nicht `APPROVED`/`SUPERSEDED`.
  - `SpecExportAccess.exportable(ApiClientContext client): List<SpecVersion>` – nur eigenes Projekt, nur exportierbare Status (für MCP-Liste).

- [x] **Step 1: Failing tests**

`SpecExportAccessTest`:
- `exportOfOtherProjectIsNotFound`
- `exportWithoutProjectIsDenied`
- `exportDeniedAfterRoleChange` (Persona-Rolle von DEV auf PO)
- `draftIsNotFound`, `inReviewIsNotFound`
- `approvedAndSupersededAreAllowed`
- `clientNullIsDenied`

`ApiTokenServiceTest`: `specExportTokenWithoutProjectIsRejected` → `DomainRuleViolation` mit Text „Der Scope spec:export braucht ein Projekt.“

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecExportAccessTest,ApiTokenServiceTest'"` → FAIL.

- [x] **Step 2: Implementieren**

- `ApiTokenService.createToken`: nach der Scope-Prüfung: `if (scopes.contains("spec:export") && projectId == null) throw new DomainRuleViolation("Der Scope spec:export braucht ein Projekt.");`
- `ApiClientContext.current()` wie oben, Principal-Typ `ApiTokenPrincipal` liegt in `identity.api`; die Klasse im Wurzelpaket darf darauf zugreifen.
- `SpecExportAccess`: Projekt der Version über `WorkItems.getById(v.getWorkItemId()).projectId()`. Rolle über `Personas.find(...)` (öffentlich, `persona`-Wurzel).

- [x] **Step 3: ApiTokenIntegrationTest prüfen**

Der bestehende Test mit Scope `spec:export` (Zeile ~149) muss ein `projectId` setzen; sonst anpassen.

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecExportAccessTest,ApiTokenServiceTest,ApiTokenIntegrationTest,ModularityTest'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(identity): require a project for spec export tokens and check export access"
```

---

### Task 5: Markdown-Paket

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/knowledge/AcceptedKnowledge.java` (öffentliches Wurzel-Interface)
- Modify: `backend/src/main/java/de/acme/speclab/knowledge/application/KnowledgeService.java` (Implementierung)
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecPackageRenderer.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecExportService.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/api/SpecExportController.java`
- Test: `backend/src/test/java/de/acme/speclab/spec/application/SpecPackageRendererTest.java` (Unit), `backend/src/test/java/de/acme/speclab/spec/SpecExportApiTest.java` (MockMvc mit Token)

**Interfaces:**
- Produces:
  - `AcceptedKnowledge`: `List<AcceptedEntry> acceptedOfKinds(UUID projectId, Set<KnowledgeKind> kinds)`; `record AcceptedEntry(KnowledgeKind kind, String title, String text)`.
  - `SpecExportService.render(UUID specVersionId, ApiClientContext client): String` – Access über `SpecExportAccess.check`, dann Renderer.
  - `SpecExportService.exportableFor(ApiClientContext client): List<UUID>` – für MCP.
- REST: `GET /api/export/specs/{vid}` → `text/markdown; charset=utf-8`.

- [x] **Step 1: Failing tests**

`SpecPackageRendererTest` (Unit, Eingabe-Records statt Entities):
- `headerHasVersionIdAndStatus`: Zeile mit `Versions-ID: <vid>` und `Status: APPROVED`.
- `supersededIsMarked`: Status `SUPERSEDED` enthält Zeile „Veraltet“.
- `requirementShowsSourcesAndKey`: Zeile „Quellen: kb:…, Pfad:Zeile“ und Schlüssel-Zeile.
- `glossaryAndStandardsAppear`.
- `assumptionsAppear`.

`SpecExportApiTest`:
- `exportMatchesRenderer` (Byte-Gleichheit mit `SpecExportService.render`).
- `exportWithoutTokenIsUnauthorized`.
- `exportWithScopeWorkflowReadOnlyIsForbidden`.

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecPackageRendererTest,SpecExportApiTest'"` → FAIL.

- [x] **Step 2: Implementieren**

- `SpecPackageRenderer.render(PackageInput)`: Eingabe ist ein Record mit Feldern aus `SpecView`, Work-Item-Key, Projektname, Entscheidungen (Titel + Status + Text), Glossar-/Standard-Einträge. Reihenfolge der Abschnitte frei (Builder), Pflicht: Versions-ID, Status, Quellen, Annahmen, Szenarien, Entscheidungen, Glossar, Standards.
- Keine generierten Implementierungsdateien.
- `KnowledgeService.acceptedOfKinds`: nur Status `ACCEPTED` des Projekts.
- Controller ruft `SpecExportService.render(vid, ApiClientContext.current().orElse(null))`; Produces `text/markdown`.

- [x] **Step 3: Grün**

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecPackageRendererTest,SpecExportApiTest,ModularityTest'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(spec): add markdown export package for approved spec versions"
```

---

### Task 6: Lesender MCP-Server unter /mcp

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/spec/mcp/SpecMcpController.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/mcp/McpRequest.java` (optional, falls Jackson-Tree nicht genügt)
- Modify: `backend/src/main/java/de/acme/speclab/identity/api/SecurityConfig.java` (Regel `.requestMatchers("/mcp").hasAuthority("SCOPE_spec:export")` vor `anyRequest()`)
- Test: `backend/src/test/java/de/acme/speclab/spec/mcp/SpecMcpApiTest.java`

**Interfaces:**
- Consumes: `SpecExportService.render`, `SpecExportService.exportableFor`, `ApiClientContext.current()`.
- Produces: `POST /mcp` mit JSON-RPC 2.0, Antwort als einzelnes JSON-Objekt (kein SSE, kein Session-Id-Header). `GET /mcp` → 405.

Protokoll-Vorgabe (Builder-Freiheit laut Design, verbindlich ist nur dies):
- `initialize` → `protocolVersion`, `capabilities` mit `resources` und `tools`, `serverInfo` name `speclab`.
- `notifications/initialized` → HTTP 202, leerer Body.
- `tools/list` → `search_specs` (Argument `query`), `get_spec` (Argument `versionId`).
- `tools/call` → `search_specs` liefert Zeilen `versionId | key | v<no> | status` der exportierbaren Versionen, deren Paket den Suchbegriff enthält (case-insensitiv). `get_spec` liefert den Paket-Text.
- `resources/list` → je exportierbare Version eine Ressource `speclab://spec/{versionId}`, MIME `text/markdown`.
- `resources/read` → Paket-Text derselben Version.
- Fehler: unbekannte Methode `-32601`; ungültige Parameter `-32602`; nicht gefunden oder verweigert `-32002` mit deutscher Meldung.
- Keine neue Abhängigkeit (Spring-AI-MCP ist nicht im Build); Jackson `JsonNode` reicht.

- [x] **Step 1: Failing tests**

`SpecMcpApiTest`:
- `withoutTokenIsRejected` (401 oder 403).
- `tokenWithoutExportScopeIsRejected` (403).
- `initializeReturnsCapabilities`.
- `resourcesReadEqualsExportEndpoint` (Byte-Gleichheit mit `GET /api/export/specs/{vid}`) – Acceptance 3.
- `resourcesListOnlyContainsOwnProject` – Review Focus 2.
- `toolsCallGetSpecMatchesExport`.
- `unknownMethodReturnsMinus32601`.
- `getReturns405`.

Run: `bash -c "cd backend && ./mvnw test -Dtest=SpecMcpApiTest"` → FAIL.

- [x] **Step 2: Implementieren**

- `@RestController`, `@PostMapping(path = "/mcp", consumes = "application/json", produces = "application/json")`, Body als `JsonNode`.
- Method-Switch auf `method`-Feld; `params` mit `ObjectNode`-Zugriff.
- `ApiClientContext.current()` – bei leerem Wert `AccessDeniedException`.
- `SecurityConfig`: Regel vor `anyRequest()` einfügen; CSRF für Bearer-Requests ist bereits ausgenommen (Zeile ~71).

- [x] **Step 3: Grün**

Run: `bash -c "cd backend && ./mvnw test -Dtest='SpecMcpApiTest,ModularityTest,SecurityConfig*'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(spec): add read-only MCP endpoint for approved spec packages"
```

---

### Task 7: Ticket-Vorschau

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/spec/domain/RequirementTicket.java` (Entity `requirement_ticket`)
- Create: `backend/src/main/java/de/acme/speclab/spec/infrastructure/RequirementTicketRepository.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/application/TicketPlanService.java`
- Create: `backend/src/main/java/de/acme/speclab/spec/application/TicketPlan.java` (Records)
- Modify: `backend/src/main/java/de/acme/speclab/spec/api/SpecController.java` (`GET /api/specs/{vid}/ticket-plan`)
- Test: `backend/src/test/java/de/acme/speclab/spec/application/TicketPlanServiceTest.java`

**Interfaces:**
- Produces:
  - `enum TicketAction { CREATE, UPDATE, CLOSE, UNCHANGED }`
  - `record PlanItem(String requirementKey, String title, List<String> scenarioTitles, List<String> blockedBy, TicketAction action, String ticketKey)` – `blockedBy` sind Titel der blockierenden Anforderungen.
  - `record TicketPlan(UUID specVersionId, List<PlanItem> items)` – Reihenfolge topologisch (Blocker zuerst).
  - `TicketPlanService.preview(UUID vid): TicketPlan`.
  - `RequirementTicket` Felder: `requirementKey`, `workItemId`, `ticketKey`, `marker`, `state`, `contentHash`, `title`, `lastSpecVersionId`.
- Inhalt pro Anforderung für Hash und Titel: `title`, `text`, Szenario-Titel in Reihenfolge.

- [x] **Step 1: Failing tests**

`TicketPlanServiceTest` (Spring, Muster `SpecServiceTest`):
- `previewCreatesOneItemPerRequirement` (Action CREATE, leere Tabelle).
- `unchangedAfterCreationIsUnchanged` (Mapping-Zeile mit gleichem Hash → UNCHANGED).
- `changedTextGivesUpdate`.
- `removedRequirementGivesClose` (Mapping ohne Anforderung in neuer Version → CLOSE).
- `unknownDependencyIsRejected` (`DomainRuleViolation`).
- `cycleIsRejected` (`DomainRuleViolation` mit „Zirkuläre“).
- `blockedByIsTitleOfBlocker`.
- `previewRequiresApprovedCurrentVersion` (DRAFT → `DomainRuleViolation`).

Run: `bash -c "cd backend && ./mvnw test -Dtest=TicketPlanServiceTest"` → FAIL.

- [x] **Step 2: Implementieren**

- Hash: SHA-256 hex über `title + "\n" + text + "\n" + scenarioTitles.join("\n")` (Hilfsmethode `contentHash`).
- Topologische Sortierung: Kahn; Zyklus → `DomainRuleViolation("Zirkuläre Abhängigkeit zwischen Anforderungen.")`.
- Entfernt: Mapping-Zeilen des Arbeitsvorgangs mit `state = CREATED`, deren `requirementKey` in der Version fehlt → `CLOSE` mit `ticketKey`.
- `ticketKey` in PlanItem: aus Mapping, sonst `null`.

- [x] **Step 3: Grün**

Run: `bash -c "cd backend && ./mvnw test -Dtest='TicketPlanServiceTest,SpecApiTest'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(spec): preview ticket plan with dependencies for approved spec versions"
```

---

### Task 8: Ticket-Anlage nach Bestätigung (idempotent)

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/integration/TicketSystem.java` (zwei Methoden)
- Modify: `backend/src/main/java/de/acme/speclab/integration/infrastructure/LocalTicketAdapter.java`
- Modify: `backend/src/main/java/de/acme/speclab/integration/infrastructure/JiraTicketSystem.java` (nur neue Methoden: `findByMarker` → `Optional.empty()`, `update` → gleiche Ablehnung wie `create`)
- Create: `backend/src/main/java/de/acme/speclab/spec/application/TicketCreationService.java`
- Modify: `backend/src/main/java/de/acme/speclab/spec/api/SpecController.java` (`POST /api/specs/{vid}/tickets`, Body `{ "confirm": boolean }`)
- Test: `backend/src/test/java/de/acme/speclab/spec/application/TicketCreationServiceTest.java`

**Interfaces:**
- Consumes: `TicketPlanService.preview`, `RequirementTicketRepository`, `TicketSystem`.
- Produces:
  - `TicketSystem#Optional<TicketView> findByMarker(String marker)` – sucht `local_ticket.description` nach Marker.
  - `TicketSystem#TicketView update(String key, TicketDraft draft)`.
  - `TicketCreationService.confirm(UUID vid, boolean confirm): List<PlanItem>` – wirft `DomainRuleViolation("Bitte die Ticket-Vorschau bestätigen.")`, wenn `confirm` false.
- Ticket-Beschreibung: Zeile `Blockiert durch: <Titel>, …` (wenn vorhanden), Schlusszeile `speclab:<requirementKey>` als Marker.
- Titel: Zeilenumbrüche durch Leerzeichen ersetzen, getrimmt, max. 200 Zeichen.

Ablauf je Item in topologischer Reihenfolge, jeder Schritt in eigener Transaktion (`TransactionTemplate`), damit ein Abbruch genau zwischen Anlage und Statusspeicherung möglich bleibt:
- CREATE: Mapping-Zeile `PENDING` speichern → `findByMarker`: wenn gefunden Ticket übernehmen, sonst `create` → Zeile auf `CREATED` mit `ticketKey` setzen.
- UPDATE: `update(key, draft)` → Hash und `lastSpecVersionId` setzen.
- CLOSE: `updateStatus(key, "Done")` → Zeile `CLOSED`.
- UNCHANGED: nur `lastSpecVersionId`.

- [x] **Step 1: Failing tests**

`TicketCreationServiceTest`:
- `withoutConfirmNoTicketIsCreated` – Review-Focus-Gegenbeleg: keine Zeile in `local_ticket`.
- `confirmCreatesOneTicketPerRequirement`.
- `secondRunCreatesNoDuplicates` – zweiter Lauf: keine neuen Tickets.
- `pendingRowWithExistingMarkerReusesTicket` – Review Focus 4: vorab `PENDING`-Zeile und `local_ticket` mit Marker, danach `confirm` → genau ein Ticket.
- `blockedByAppearsInDescription`.
- `ticketTitleIsSingleLine` – Review Focus 5: Anforderungstitel mit `\n` → Ticket-Titel ohne Zeilenumbruch.
- `closeSetsTicketDone`.

Run: `bash -c "cd backend && ./mvnw test -Dtest=TicketCreationServiceTest"` → FAIL.

- [x] **Step 2: Implementieren**

- `LocalTicketAdapter.findByMarker`: `SELECT ... FROM local_ticket WHERE description LIKE :m` mit `m = "%" + marker + "%"` (Marker enthält kein `%`).
- `LocalTicketAdapter.update`: `UPDATE local_ticket SET title = :t, description = :d WHERE key = :k` dann `get(key)`.
- Keine Jira-Schreibaktion.

- [x] **Step 3: Grün**

Run: `bash -c "cd backend && ./mvnw test -Dtest='TicketCreationServiceTest,LocalAdaptersTest,JiraTicketSystemTest,TicketPlanServiceTest'"` → PASS.

- [x] **Step 4: Commit**

```bash
git add backend/src
git commit -m "feat(spec): create tickets from confirmed plan idempotently"
```

---

### Task 9: Oberfläche für Vorschau und Rückfragen

**Files:**
- Create: `frontend/src/features/spec/TicketPlanPanel.tsx`
- Create: `frontend/src/features/spec/TicketPlanPanel.test.tsx`
- Create: `frontend/src/features/spec/SpecQuestions.tsx`
- Create: `frontend/src/features/spec/SpecQuestions.test.tsx`
- Modify: `frontend/src/api/schema.d.ts` (neue Pfade) – per `npm run api:gen` mit laufendem Backend, sonst von Hand wie in Welle 4
- Modify: `frontend/src/pages/workitem/*` (dort, wo die Spec angezeigt wird) – Panel und Fragen einbinden

**Interfaces:**
- Consumes: REST aus Tasks 3, 7, 8.
- Produces: Komponenten `TicketPlanPanel({ specVersionId })`, `SpecQuestions({ specVersionId })`.

Verhalten (Pflicht):
- Vorschau zeigt je Anforderung Titel, Szenarien, „Blockiert durch“ und Aktion (Anlegen, Aktualisieren, Schließen, unverändert).
- Schaltfläche „Tickets anlegen“ ist deaktiviert, bis die Checkbox „Ich habe die Vorschau geprüft“ aktiv ist.
- Fragen-Liste zeigt offene und beantwortete Fragen; Formular zum Stellen; Antwort-Formular nur für die Rollen PO und BA (Rolle aus bestehendem Persona-Kontext).
- Alle Texte auf Deutsch. Buttons mit Text, keine Icons ohne Beschriftung.

- [x] **Step 1: Failing tests**

- `TicketPlanPanel.test.tsx`: `confirmButtonDisabledUntilChecked`; `postsConfirmTrueAfterCheck`.
- `SpecQuestions.test.tsx`: `rendersOpenAndAnsweredQuestions`; `askFormSubmitsText`.

Run: `cd frontend && npm run test -- --pool=threads TicketPlanPanel SpecQuestions` → FAIL.

- [x] **Step 2: Implementieren, Schema, Lint**

Run: `cd frontend && npm run test -- --pool=threads` (Vollständiger Lauf), `npm run lint`, `npm run build`.
Expected: alle grün.

- [x] **Step 3: Commit**

```bash
git add frontend
git commit -m "feat(frontend): add ticket plan preview and spec questions"
```

---

### Task 10: Dokumentation und Gesamtprüfung

**Files:**
- Modify: `docs/08-operations.md` (MCP-Anbindung: URL `/mcp`, Token mit `spec:export` und Projekt, Rollen; Repository nur lesend; Ticket-Anlage nur lokal)
- Modify: `docs/superpowers/specs/2026-10-20-speclab-sdlc-welle5-uebergabe-design.md` (Status „umgesetzt“)

- [x] **Step 1: Gesamtprüfung Backend**

Run (Hintergrund, Timeout mindestens 900000 ms): `bash -c "cd backend && ./mvnw verify"`
Expected: BUILD SUCCESS, alle Tests grün (Welle-4-Stand: 513 Tests, plus neue).

- [x] **Step 2: Gesamtprüfung Frontend**

Run: `cd frontend && npm run lint && npm run test -- --pool=threads && npm run build`
Expected: grün.

- [x] **Step 3: Gesamtreview**

Frischer Reviewer (Opus) über den gesamten Branch gegen Spec und Review Focus. Befunde nach dem Muster der Welle 4 beheben.

- [x] **Step 4: Commit**

```bash
git add docs
git commit -m "docs: document Welle 5 export, MCP and ticket flow"
```

---

## Self-Review (Plan-Autor)

- Spec-Abdeckung: Ziel 1 (Vorschau, Anlage, Blockiert durch) T7, T8; Ziel 2 (Idempotenz) T8; Ziel 3 (Paket und MCP) T5, T6; Ziel 4 (Rückfragen) T3; Ziel 5 (Repository-Schreibpfade) T2; Entscheidung Token-Regeln T4; Abnahme 1–8 durch T3, T4, T5, T6, T7, T8 abgedeckt.
- Typen: `ApiClientContext`, `SpecExportAccess`, `SpecExportService`, `TicketPlan`/`PlanItem`/`TicketAction`, `RequirementTicket` und `TicketSystem`-Erweiterungen durchgehend gleich benannt.
- Offen und bewusst beim Builder: Form des Pakets (Überschriften), Protokolldetails des MCP.
