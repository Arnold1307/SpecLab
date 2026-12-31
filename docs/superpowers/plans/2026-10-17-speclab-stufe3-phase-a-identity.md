# Stufe 3 Phase A — Identity & Security Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the self-asserted `X-Persona` header with database-backed username/password login, server-side sessions, and admin-managed accounts, so every API action is attributable to an authenticated persona and destructive or spoofable endpoints are closed.

**Architecture:** A new `identity` module (Spring Modulith) owns `app_users` (1:1 to the existing `persona` row), BCrypt password hashing, Spring Security with a stateful session cookie persisted to Postgres through Spring Session JDBC, and admin endpoints. `CurrentPersona` keeps its interface but is now resolved from the authenticated principal, so the 14 controllers that inject it stay unchanged. Demo accounts are seeded by Java code in the `demo` profile; a non-demo install bootstraps its first admin from environment variables.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Security 7 (Boot-managed), Spring Session JDBC, Flyway 11, PostgreSQL 17, Testcontainers; React 19, TypeScript, Vitest, openapi-typescript (`npm run api:gen`).

**Spec:** `docs/superpowers/specs/2026-10-16-speclab-stufe3-de-prototyping-design.md` (sections 6.2 A and 6.3 A). Executors read both.

## Global Constraints

- Sessions are server-side, stored in Postgres, cookie `HttpOnly` and `SameSite=Lax`. No JWT.
- Passwords hashed with BCrypt (Spring Security default strength).
- Personas remain the domain identity. No existing foreign key changes.
- `ADMIN` is an account flag on `app_users`, never a value of `shared.Role` (`RE, DEV, QA, PO` stays as is).
- No `X-Persona` header and no `personaId` read from request body or query after this phase.
- Flyway `clean` is allowed only under the `demo` profile.
- Demo reset is only reachable under the `demo` profile and only for ADMIN.
- Unauthenticated `/api/**` requests get `401` as ProblemDetail, never a redirect.
- Login failures return the same response for unknown user and wrong password.
- Usernames are stored trimmed and lower-case.
- Each phase is one branch (`stufe-3-a-identity`) and one PR into `main`.

## Review Focus

1. **Wrong password vs. unknown username** — both return identical `401` body and similar timing; no account enumeration. (Task 2)
2. **Session outlives the account** — disabling an account or resetting the DB terminates its existing sessions; the next request gets `401`, not a stale identity. (Tasks 5, 6)
3. **Missing or stale CSRF token on a POST** — returns `403`, not `500`, and the SPA recovers by re-fetching `/api/auth/me`. (Task 2, Task 8)
4. **Non-admin or disabled-persona operations on admin endpoints** — `403` for non-admin; creating an account for an unknown persona id returns `400`; duplicate username returns `409`. (Task 5)
5. **Server restart with an existing session cookie** — session is restored from Postgres; a cookie for a deleted session returns `401` and the frontend shows the login page without crashing. (Tasks 2, 8)

---

### Task 1: Identity module foundation (accounts, schema, password hashing)

**Files:**
- Modify: `backend/pom.xml` (add `spring-boot-starter-security`, Spring Session JDBC starter `spring-boot-starter-session-jdbc` — verify coordinates against the Boot 4.1 BOM, `spring-security-test` in test scope)
- Create: `backend/src/main/resources/db/migration/V6__identity.sql`
- Create: `backend/src/main/java/de/acme/speclab/identity/package-info.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/domain/AppUser.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/infrastructure/AppUserRepository.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/application/AccountService.java`
- Test: `backend/src/test/java/de/acme/speclab/identity/AccountServiceTest.java`

**Interfaces:**
- Consumes: `persona.Personas.find(String id)` (existing; used to validate `personaId`).
- Produces:
  - `AppUser` entity, table `app_users`: `UUID id`, `String username` (unique), `String passwordHash`, `String personaId` (FK `persona.id`, unique), `boolean admin`, `boolean enabled`, `Instant createdAt`.
  - `AccountService`:
    - `AppUser create(String username, String rawPassword, String personaId, boolean admin)` — normalizes username; throws `DomainRuleViolation` on duplicate username or duplicate persona link (mapped to 409 by the existing `GlobalExceptionHandler`); throws `DomainRuleViolation` if persona is unknown (400 mapping, see Task 5).
    - `Optional<AppUser> authenticate(String username, String rawPassword)` — returns empty for unknown user, wrong password, or disabled account, with no distinction.
    - `long count()`.
  - `PasswordEncoder` bean: `BCryptPasswordEncoder` (default strength).

**Schema (`V6__identity.sql`):** `CREATE TABLE app_users (...)` with `persona_id varchar(32) NOT NULL UNIQUE REFERENCES persona(id)`, `username varchar(64) NOT NULL UNIQUE`, `password_hash varchar(100) NOT NULL`, `admin boolean NOT NULL DEFAULT false`, `enabled boolean NOT NULL DEFAULT true`, `created_at timestamptz NOT NULL DEFAULT now()`. Append the Spring Session JDBC PostgreSQL schema (`SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`) copied verbatim from the `spring-session-jdbc` jar's `schema-postgresql.sql` so Flyway owns the schema. Do not change V1–V5.

- [x] **Step 1: Write the failing test**

```java
@Test void createNormalizesUsername() {
    var user = accounts.create("  Lena.Muster ", "pw-12345678", "lena", false);
    assertThat(user.getUsername()).isEqualTo("lena.muster");
}

@Test void duplicateUsernameIsRejected() {
    accounts.create("tom", "pw-12345678", "tom", false);
    assertThatThrownBy(() -> accounts.create("TOM", "pw-12345678", "sara", false))
        .isInstanceOf(DomainRuleViolation.class);
}

@Test void authenticateFailsIdenticallyForUnknownAndWrongPassword() {
    accounts.create("lena", "pw-12345678", "lena", false);
    assertThat(accounts.authenticate("nobody", "x")).isEmpty();
    assertThat(accounts.authenticate("lena", "wrong")).isEmpty();
    assertThat(accounts.authenticate("lena", "pw-12345678")).isPresent();
}

@Test void disabledAccountCannotAuthenticate() { /* set enabled=false via repository, expect empty */ }
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=AccountServiceTest`
Expected: FAIL (classes do not exist / compilation error).

- [x] **Step 3: Implement the migration, entity, repository, and `AccountService`**

Use `PasswordEncoder.encode/matches`. Normalize via `strip().toLowerCase(Locale.ROOT)`. Persona validation through `Personas.find`.

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=AccountServiceTest,SchemaTest,ModularityTest`
Expected: PASS. `SchemaTest` confirms `hibernate.ddl-auto: validate` still matches the new entity.

- [x] **Step 5: Commit**

```bash
git add backend/pom.xml backend/src/main/resources/db/migration/V6__identity.sql backend/src/main/java/de/acme/speclab/identity backend/src/test/java/de/acme/speclab/identity
git commit -m "feat(identity): add app_users accounts with BCrypt and session schema"
```

---

### Task 2: Security filter chain, login/logout/me, 401 entry point

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/identity/api/SecurityConfig.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/api/AuthController.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/api/SpeclabPrincipal.java`
- Modify: `backend/src/main/resources/application.yml` (`spring.session.store-type: jdbc`, `spring.session.jdbc.initialize-schema: never`, `server.servlet.session.timeout: 30m`, `server.servlet.session.cookie.same-site: lax`, `server.servlet.session.cookie.http-only: true`)
- Test: `backend/src/test/java/de/acme/speclab/identity/AuthApiTest.java`

**Interfaces:**
- Consumes: `AccountService.authenticate` (Task 1).
- Produces:
  - `record SpeclabPrincipal(UUID accountId, String username, String personaId, boolean admin)` — the `Authentication` principal.
  - Endpoints:
    - `GET /api/auth/status` → `{ "accountsExist": boolean }` — public; used by the login page to show the "no accounts yet" message.
    - `POST /api/auth/login` body `{ "username", "password" }` → 200 with `{ "personaId", "username", "admin" }` and session cookie; 401 ProblemDetail `"Anmeldung fehlgeschlagen"` otherwise.
    - `POST /api/auth/logout` → 204, invalidates session.
    - `GET /api/auth/me` → 200 `{ "personaId", "username", "admin" }`, 401 if not logged in.
  - Security rules: `/api/auth/status`, `/api/auth/login`, `/api/auth/me` and static/non-API paths are `permitAll` (`/api/auth/me` returns its own 401). All other `/api/**` require authentication. Unauthenticated API requests get 401 ProblemDetail via a custom `AuthenticationEntryPoint`.
  - CSRF: `CookieCsrfTokenRepository.withHttpOnlyFalse()` with a request handler that materializes the token on `GET /api/auth/me` and `/api/auth/status`. SPA sends header `X-XSRF-TOKEN`.
  - `/v3/api-docs/**` and `/swagger-ui/**` stay `permitAll` for now (Phase C revisits).

- [x] **Step 1: Write the failing tests**

```java
@Test void apiRouteWithoutSessionReturns401() throws Exception {
    mvc.perform(get("/api/features")).andExpect(status().isUnauthorized())
       .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
}

@Test void loginWithCorrectCredentialsCreatesSession() throws Exception {
    // POST /api/auth/login {"username":"lena","password":"<demo password>"} -> 200, Set-Cookie: SESSION=...
}

@Test void wrongPasswordAndUnknownUserReturnIdenticalBody() throws Exception {
    // compare response bodies for ("lena","wrong") and ("nobody","x") -> equal
}

@Test void meReturnsPersonaForSession() throws Exception { /* login, then GET /api/auth/me -> personaId "lena" */ }

@Test void logoutInvalidatesSession() throws Exception { /* login, logout 204, then /api/features -> 401 */ }

@Test void postWithoutCsrfTokenIsForbidden() throws Exception {
    // POST /api/auth/logout without XSRF token -> 403
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=AuthApiTest`
Expected: FAIL (404 or 200 on previously open routes).

- [x] **Step 3: Implement `SecurityConfig`, `AuthController`, `SpeclabPrincipal`**

Use `SecurityFilterChain` bean with `authorizeHttpRequests`, `exceptionHandling().authenticationEntryPoint(...)` writing `application/problem+json` with status 401 and title `"Nicht angemeldet"`. Login uses `AuthenticationManager` backed by a `UserDetailsService` that delegates to `AccountService.authenticate`, or a direct call that stores `SecurityContext` in the session (`SecurityContextRepository`) — builder's choice, but the session must be the Spring Session JDBC one. Keep `PersonaFilter` in place until Task 3.

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=AuthApiTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add backend/src/main/java/de/acme/speclab/identity backend/src/main/resources/application.yml backend/src/test/java/de/acme/speclab/identity
git commit -m "feat(identity): add session login, logout, me and 401 entry point"
```

---

### Task 3: `CurrentPersona` resolves from the session; remove `X-Persona`

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/persona/api/PersonaConfig.java` (bean now reads `SecurityContextHolder` → `SpeclabPrincipal.personaId()` → `PersonaService.find`)
- Delete: `backend/src/main/java/de/acme/speclab/persona/api/PersonaFilter.java`
- Modify: `backend/src/main/java/de/acme/speclab/persona/api/PersonaController.java` (`/api/personas` now requires auth; remove the filter exclusion)
- Test: `backend/src/test/java/de/acme/speclab/identity/CurrentPersonaTest.java`

**Interfaces:**
- Consumes: `SpeclabPrincipal` (Task 2), `PersonaService.find` (existing).
- Produces: `CurrentPersona` interface unchanged (`PersonaView get()`). It is request-scoped and must be used only on the request thread (existing constraint; keep it).

- [x] **Step 1: Write the failing test**

```java
@Test void currentPersonaMatchesLoggedInAccount() throws Exception {
    // login as "tom" -> GET /api/overview/my-day (or any endpoint whose response includes the acting persona) -> persona id "tom"
}

@Test void headerIsIgnored() throws Exception {
    // login as "tom" with header X-Persona: lena -> acting persona is still "tom"
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=CurrentPersonaTest`
Expected: FAIL (header-based resolution still active).

- [x] **Step 3: Implement**

Delete `PersonaFilter`; change `PersonaConfig.currentPersona()` to read the principal from `SecurityContextHolder` and resolve the `PersonaView` via `Personas.find`. Grep for `PersonaFilter.ATTR` and remove every reference.

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=CurrentPersonaTest,PersonaApiTest,ModularityTest`
Expected: PASS. `PersonaApiTest` assertions that relied on the header are rewritten in Task 7; if they fail here, leave them failing only until Task 7 and mark the failing names in the commit message.

- [x] **Step 5: Commit**

```bash
git add -A backend/src/main/java/de/acme/speclab/persona backend/src/test/java/de/acme/speclab/identity
git commit -m "feat(persona): resolve CurrentPersona from authenticated session, drop X-Persona"
```

---

### Task 4: Close the `personaId` override in the workflow API

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/workflow/api/WorkflowController.java` (lines ~84–87, ~116–118, ~126–128)
- Modify: the `ApproveRequest` record in `workflow/api` (remove `personaId` component)
- Test: `backend/src/test/java/de/acme/speclab/workflow/api/WorkflowApprovalSpoofTest.java`

**Interfaces:**
- Consumes: `CurrentPersona` (Task 3).
- Produces: `POST /api/features/{featureId}/workflow/approve` body `{ "decision", "comment" }` only. `GET .../pending` and `GET .../workflow` no longer accept `personaId` query params; they use `CurrentPersona`.

- [x] **Step 1: Write the failing test**

```java
@Test void approvalIsRecordedForLoggedInPersonaRegardlessOfBody() throws Exception {
    // login as "lena"; POST approve with body {"decision":"APPROVED","personaId":"tom"}
    // assert recorded approval's personaId == "lena"
}

@Test void pendingApprovalsIgnoreQueryPersonaId() throws Exception {
    // login as "lena"; GET pending?personaId=tom -> results equal to GET pending without the param
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=WorkflowApprovalSpoofTest`
Expected: FAIL.

- [x] **Step 3: Implement**

Replace the three ternary blocks with `currentPersona.get().id()`. Remove the `personaId` record component and the two `@RequestParam` declarations. Unknown JSON properties are ignored by Spring Boot's default Jackson config; do not add `@JsonIgnoreProperties` on purpose. Confirm with the test.

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=WorkflowApprovalSpoofTest,WorkflowApiTest`
Expected: PASS. `WorkflowApiTest` requests that send `X-Persona` are migrated in Task 7.

- [x] **Step 5: Commit**

```bash
git add backend/src/main/java/de/acme/speclab/workflow/api backend/src/test/java/de/acme/speclab/workflow/api/WorkflowApprovalSpoofTest.java
git commit -m "fix(workflow): take acting persona from session, not request body or query"
```

---

### Task 5: Account administration, bootstrap admin, and session revocation

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/identity/api/AdminUserController.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/application/BootstrapAdminRunner.java`
- Create: `backend/src/main/java/de/acme/speclab/identity/application/SessionRevocation.java`
- Modify: `backend/src/main/resources/application.yml` (document env names; no defaults)
- Test: `backend/src/test/java/de/acme/speclab/identity/AdminUserApiTest.java`, `BootstrapAdminRunnerTest.java`

**Interfaces:**
- Consumes: `AccountService` (Task 1), `SpeclabPrincipal` (Task 2).
- Produces:
  - `GET /api/admin/users` (ADMIN) → list of `{ id, username, personaId, admin, enabled }`.
  - `POST /api/admin/users` (ADMIN) body `{ username, password, personaId, admin }` → 201; 400 unknown persona; 409 duplicate username or persona already linked.
  - `PATCH /api/admin/users/{id}` (ADMIN) body `{ enabled }` → 200; disabling terminates all sessions of that account via `SessionRevocation.revokeFor(UUID accountId)`.
  - `POST /api/auth/password` (authenticated) body `{ currentPassword, newPassword }` → 204; 400 on wrong current password; minimum length 10 for `newPassword`.
  - Bootstrap: `BootstrapAdminRunner` (`ApplicationRunner`, active when profile `demo` is **not** set) — if `accountService.count() == 0` and env `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` is set, it creates an admin with `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` (min 10 chars) linked to `SPECLAB_BOOTSTRAP_ADMIN_PERSONA`. If username is set but password or persona is missing, startup fails with a message naming the missing variable. If no username is set and no accounts exist, startup succeeds and `/api/auth/status` reports `accountsExist: false`.
  - `SessionRevocation.revokeFor(UUID accountId)` uses Spring Session's `FindByIndexNameSessionRepository` with the principal name index (`username`) and deletes the sessions.

- [x] **Step 1: Write the failing tests**

```java
@Test void nonAdminGets403OnAdminRoutes() throws Exception { /* login tom (admin=false) -> GET /api/admin/users -> 403 */ }
@Test void createAccountForUnknownPersonaIs400() throws Exception { /* admin creates with personaId "nobody" -> 400 */ }
@Test void duplicatePersonaLinkIs409() throws Exception { /* persona already linked -> 409 */ }
@Test void disablingAccountEndsItsSession() throws Exception { /* tom logged in in session A; admin disables tom; session A GET /api/features -> 401 */ }
@Test void passwordChangeRequiresCurrentPassword() throws Exception { /* wrong current -> 400 */ }
@Test void bootstrapCreatesAdminWhenNoAccountsExist() { /* env set, zero accounts -> one admin account */ }
@Test void bootstrapFailsFastWhenPasswordMissing() { /* username set, password unset -> startup failure naming SPECLAB_BOOTSTRAP_ADMIN_PASSWORD */ }
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=AdminUserApiTest,BootstrapAdminRunnerTest`
Expected: FAIL.

- [x] **Step 3: Implement**

ADMIN check: `@PreAuthorize("@adminGuard.check()")` is not required — use `hasAuthority("ROLE_ADMIN")` by mapping `admin=true` to the `ROLE_ADMIN` authority in `SpeclabPrincipal.getAuthorities()`, and enable `@EnableMethodSecurity` or a matcher `/api/admin/**`. Persona-link uniqueness is enforced by the DB unique constraint; translate the constraint violation to `DomainRuleViolation` in `AccountService.create`. Bootstrap runs once and is idempotent.

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=AdminUserApiTest,BootstrapAdminRunnerTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add backend/src/main/java/de/acme/speclab/identity backend/src/main/resources/application.yml backend/src/test/java/de/acme/speclab/identity
git commit -m "feat(identity): add admin account management, password change, bootstrap admin"
```

---

### Task 6: Demo profile — account seeding and reset hardening

**Files:**
- Create: `backend/src/main/resources/application-demo.yml` (sets `spring.flyway.clean-disabled: false`)
- Modify: `backend/src/main/resources/application.yml` (`spring.flyway.clean-disabled: true` globally)
- Modify: `backend/src/main/java/de/acme/speclab/demo/api/DemoController.java` (split: `status` stays; `reset` moves to a new class)
- Create: `backend/src/main/java/de/acme/speclab/demo/api/DemoResetController.java` (`@Profile("demo")`, `@PreAuthorize` ADMIN)
- Create: `backend/src/main/java/de/acme/speclab/identity/application/DemoAccountSeeder.java` (`@Profile("demo")`, `ApplicationRunner` and a public `seed()` method called after reset)
- Test: `backend/src/test/java/de/acme/speclab/demo/DemoResetSecurityTest.java`

**Interfaces:**
- Consumes: `AccountService.create` (Task 1), `SessionRevocation` (Task 5).
- Produces:
  - `DemoAccountSeeder.seed()` — idempotent: creates `lena`, `tom`, `sara`, `paul` (username = persona id) linked to the same persona id, password `DEMO_PASSWORD = "speclab-demo"`, `admin=true` for `lena` only. Documented in README.
  - `POST /api/demo/reset` (profile `demo`, ADMIN) → 204. Order: `flyway.clean()` → `flyway.migrate()` → `demoAccountSeeder.seed()`. All sessions are invalidated by the clean (Spring Session tables are dropped with it).
  - Outside the `demo` profile the reset route does not exist: 404.

**Note (decision):** the design doc says `clean-disabled: true` globally *and* keeps reset. Those conflict, since Flyway's `clean()` is blocked by that flag. Resolution: global `true`, `demo` profile `false`. Record this in the commit message.

- [x] **Step 1: Write the failing tests**

```java
@Test void resetRequiresAdmin() { /* login tom -> POST /api/demo/reset -> 403 */ }
@Test void resetAsAdminRestoresDemoAccounts() { /* lena (admin) -> reset -> 204 -> login tom with demo password -> 200 */ }
@Test void resetRouteAbsentOutsideDemoProfile() { /* profile "prod-like" test slice -> POST reset -> 404 */ }
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./backend/mvnw -pl backend test -Dtest=DemoResetSecurityTest,DemoApiTest`
Expected: FAIL.

- [x] **Step 3: Implement**

Keep `DemoApiTest`'s seed-count assertions working: it runs under the `demo` profile and seed data still lives in V2/V5 (moved in Phase C).

- [x] **Step 4: Run tests to verify they pass**

Run: `./backend/mvnw -pl backend test -Dtest=DemoResetSecurityTest,DemoApiTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add backend/src/main/resources backend/src/main/java/de/acme/speclab/demo backend/src/main/java/de/acme/speclab/identity backend/src/test/java/de/acme/speclab/demo
git commit -m "fix(demo): admin-only reset under demo profile; clean disabled globally"
```

---

### Task 7: Migrate the test suite from `X-Persona` to authenticated requests

**Files:**
- Create: `backend/src/test/java/de/acme/speclab/identity/AsPersona.java` (test helper)
- Modify (replace `.header("X-Persona", …)` usages, 103 occurrences in 8 files): `DemoApiTest`, `FeatureApiTest`, `OverviewApiTest`, `PersonaApiTest`, `ReviewFlowTest`, `SpecApiTest`, `WorkflowApiTest`, `WorkshopApiTest`
- Modify: `backend/load-test.js` (log in first with the demo account; send session cookie; persona `'sarah'` → `'sara'` bug fix from audit)

**Interfaces:**
- Produces: `static RequestPostProcessor AsPersona.as(String personaId)` — sets an authenticated `SpeclabPrincipal` in the security context for that request; used as `mvc.perform(get(...).with(AsPersona.as("lena")))`. No real login in unit slices; `AuthApiTest` covers the real login path.

- [x] **Step 1: Write the failing check**

Add a test `NoXPersonaHeaderLeftTest` that greps `src/test` for `X-Persona` and fails if any remain. (Cheap guardrail, deleted in Phase C.)

- [x] **Step 2: Run to verify it fails**

Run: `./backend/mvnw -pl backend test -Dtest=NoXPersonaHeaderLeftTest`
Expected: FAIL listing the 103 usages.

- [x] **Step 3: Implement**

Mechanical replacement: `.header("X-Persona", "lena")` → `.with(AsPersona.as("lena"))`. Do not change assertions. Run the whole suite and fix only what the auth change legitimately affects.

- [x] **Step 4: Run full backend suite**

Run: `./backend/mvnw -pl backend verify`
Expected: PASS, including `ModularityTest`, `SchemaTest`, `ApplicationStartsTest`, `NoXPersonaHeaderLeftTest`.

- [x] **Step 5: Commit**

```bash
git add backend/src/test backend/load-test.js
git commit -m "test: migrate suite from X-Persona header to authenticated test helper"
```

---

### Task 8: Frontend — login, session-based persona, remove header dropdown

**Files:**
- Modify: `frontend/src/api/client.ts` (remove `X-Persona`; add `X-XSRF-TOKEN` for unsafe methods, read from `XSRF-TOKEN` cookie; on 401 dispatch a logout event)
- Modify: `frontend/src/api/workflowApi.ts:18`, `frontend/src/api/stufe2Hooks.ts:63`, `frontend/src/api/useEventStream.ts:35` (remove duplicated `X-Persona`; reuse the shared client helper)
- Modify: `frontend/src/app/PersonaProvider.tsx` (replace localStorage + `'lena'` fallback with `GET /api/auth/me`; keep the `usePersona()` hook name so consumers do not change; expose `logout()`)
- Create: `frontend/src/pages/LoginPage.tsx` (username + password, error message from ProblemDetail, shows "Noch keine Konten angelegt" when `/api/auth/status` says so)
- Modify: `frontend/src/app/Header.tsx` (remove persona `<select>`; add logout button; keep search)
- Modify: `frontend/src/app/AppLayout.tsx` (render `LoginPage` when not authenticated; no protected render before `/api/auth/me` resolves)
- Modify: `frontend/src/main.tsx` (remove the global `invalidateQueries` on persona change — persona no longer changes on the client)
- Create (generated): regenerate `frontend/src/api/schema.d.ts` with `npm run api:gen` against the running backend so auth types are real, not hand-typed
- Test: `frontend/src/__tests__/auth.test.tsx`; update `frontend/src/app/PersonaProvider.test.*` and `frontend/src/__tests__/api/client.test.*`

**Interfaces:**
- Consumes: Task 2 endpoints (`/api/auth/status`, `/api/auth/login`, `/api/auth/logout`, `/api/auth/me`).
- Produces: `usePersona(): { personaId: string; username: string; admin: boolean; logout(): Promise<void> }`; `login(username, password): Promise<void>` on the provider; `LoginPage` route rendered when `me` returns 401.

- [x] **Step 1: Write the failing tests**

```ts
test('client sends no X-Persona header and includes XSRF token on POST', async () => { /* mock fetch, assert headers */ });
test('401 from /api/features shows login page', async () => { /* render AppLayout with me=401 -> login form visible */ });
test('wrong password shows generic error', async () => { /* 401 -> "Anmeldung fehlgeschlagen" */ });
test('persona select is gone from the header', () => { /* no combobox named Persona */ });
```

- [x] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npm run test -- auth client PersonaProvider`
Expected: FAIL.

- [x] **Step 3: Implement** (`fetch` with `credentials: 'same-origin'` is the default; no custom cookie handling)

- [x] **Step 4: Run tests and lint**

Run: `cd frontend && npm run lint && npm run test && npm run build`
Expected: PASS. Playwright E2E is not run in this phase; it is rewritten in Phase B.

- [x] **Step 5: Commit**

```bash
git add frontend/src
git commit -m "feat(frontend): session login page, drop persona header selection"
```

---

### Task 9: Admin account page (minimal)

**Files:**
- Create: `frontend/src/pages/AdminUsersPage.tsx` (list, create form, enable/disable toggle; visible only when `admin === true`)
- Create: `frontend/src/features/admin/adminHooks.ts` (React Query hooks against `/api/admin/users`, typed from regenerated schema)
- Modify: route table (`frontend/src/app/` router) — add `/admin/users`; add link in sidebar for admins
- Test: `frontend/src/__tests__/adminUsers.test.tsx`

**Interfaces:**
- Consumes: `/api/admin/users` (Task 5), `usePersona().admin`.
- Produces: none for later tasks.

- [x] **Step 1: Write the failing test** — non-admin does not see the sidebar link; admin sees list and can create an account (form error on 409 shown inline).
- [x] **Step 2: Run to verify it fails** — `cd frontend && npm run test -- adminUsers` → FAIL.
- [x] **Step 3: Implement.**
- [x] **Step 4: Run** — `cd frontend && npm run lint && npm run test` → PASS.
- [x] **Step 5: Commit** — `git commit -m "feat(frontend): minimal admin account page"`.

---

### Task 10: CI skeleton and documentation

**Files:**
- Create: `.github/workflows/ci.yml`
- Modify: `README.md` (login section: demo accounts + password, bootstrap env vars for non-demo)
- Modify: `docs/06-api-reference.md` (replace the `X-Persona` section with the auth flow; note CSRF header)

**Interfaces:** none.

- [x] **Step 1: Write the workflow** — two jobs on `push` to `main` and `pull_request`, with `concurrency: group: ci-${{ github.ref }}, cancel-in-progress: true`:
  - `backend`: `ubuntu-latest`, Java 21 (temurin), `./backend/mvnw -B verify` (Testcontainers runs on the ubuntu runner's Docker).
  - `frontend`: `ubuntu-latest`, Node LTS, `npm ci`, `npm run lint`, `npm run test`, `npm run build` in `frontend/`.
  Path filters: backend job only when `backend/**` changes; frontend job only when `frontend/**` changes; both on changes to `.github/workflows/ci.yml`.
- [x] **Step 2: Verify locally** — `./backend/mvnw -B verify` and `cd frontend && npm run lint && npm run test && npm run build` both pass before pushing. Expected: green.
- [x] **Step 3: Push branch, open PR** (see Phase A PR criteria below) and confirm both jobs green on the PR.
- [x] **Step 4: Commit** — `git commit -m "ci: add backend and frontend pipeline; document auth"`.

---

## Phase A acceptance (from design §6.3)

- Every `/api/**` route except the auth endpoints returns `401` without a session (`AuthApiTest`).
- Approvals cannot be recorded under a different persona than the logged-in account (`WorkflowApprovalSpoofTest`).
- `POST /api/demo/reset` returns `404` outside the `demo` profile and `403` for non-admin under it (`DemoResetSecurityTest`).
- The existing domain tests pass with only the authentication helper changed (`mvn verify` green after Task 7).
- CI runs on the PR and is green.

## Notes for the executor

- The demo password `speclab-demo` is a documented demo value, not a secret. It must never be the bootstrap path for a non-demo install.
- Keep `PersonaFilter` deletion and the `X-Persona` test guard in the same commit as the frontend header removal if a broken intermediate state would block CI; otherwise keep the task order.
- Phase B (E2E rewrite, schema drift, fabricated UI content) and Phase C (Compose/Docker/Actuator, moving seeds out of migrations) get their own plans after Phase A merges.
