# Stufe 4 Welle 1 — SSO, Projekte & Rollen Implementation Plan

> **Status:** COMPLETED. All backend tests (429/429) and frontend tests (141/141) pass green, Vite build succeeds with zero errors.

**Goal:** Transform SpecLab from a single-team silo into an enterprise-ready, multi-project platform with OIDC/SSO company login, project boundaries, project-scoped roles for domain gates, and personal/service API tokens for agents and CI pipelines.

**Architecture:**
- **New Modulith module `project`**: Encapsulates `Project`, `ProjectMembership`, and `ProjectGroupMapping`. Exposes a clear interface (`Projects`, `ProjectAccess`) for project lookup and access control.
- **WorkItem Project Scoping**: `WorkItem` references `project_id`. All existing items are migrated to `DEFAULT`. Queries for boards, inbox, and my-day filter by active project. Unassigned projects return HTTP 404 (non-enumerable).
- **Project-Scoped Gates**: `ApprovalService` verifies roles against `ProjectMembership.roles` for the work item's project (fail-closed: no membership or role mismatch = 403 / DomainRuleViolation).
- **Identity & SSO (OIDC)**: `app_users` gets `auth_source` (`LOCAL` vs. `OIDC`). Spring Security `oauth2Login` alongside form login. Just-in-time (JIT) provisioning creates an `app_user` and linked `Persona` on first SSO login, mapping IdP `groups` claims to project roles. `speclab.auth.local-login-enabled` can disable password login in production while preserving an emergency admin.
- **API Tokens**: Table `api_token` stores SHA-256 hashes of `slk_` tokens. Bearer token filter authenticates agents and CI scripts. **Critical invariant:** API tokens are strictly prohibited from approving workflow gates (`workflow:approve` is never granted to a token; approval requires a human session).

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Security 7 (`spring-boot-starter-oauth2-client`), Spring Session JDBC, Spring Modulith, Flyway 11, PostgreSQL 17, React 19, TypeScript, Tailwind CSS, Lucide icons, Vitest.

**Spec:** `docs/superpowers/specs/2026-10-17-speclab-stufe4-sso-projekte-rollen-design.md`.

---

## Global Constraints

- **Single Branch & Clean Commits:** All work is done on branch `feature/stufe4-welle1-sso-projekte-rollen`.
- **Modulith Boundaries:** `feature`, `workflow`, and `identity` modules interact with `project` via explicit Spring service interfaces. No cyclic dependencies (`mvnw test` passes `ApplicationModules.of(SpeclabApplication.class).verify()`).
- **Fail-Closed Permissions:** Project access checks return 404 for non-members (preventing project name enumeration). Approvals fail closed if the user lacks the specific project role.
- **Human-Only Approvals:** Gates cannot be passed using API tokens. Tokens calling `/workflow/approve` receive 403.
- **Demo Works Out-of-the-Box:** The `demo` profile provides initial default and sample project memberships without external IdP requirements.
- **Backward Compatibility:** All existing unit and integration tests remain green; migration `V9` assigns legacy data to the default project.

---

## Review Focus

1. **Project Isolation & Anti-Enumeration:** Non-members querying an existing project receive 404, identical to non-existent project IDs.
2. **Approval Gate Enforcement:** A user with `PO` globally but only `VIEWER` or no membership in Project B cannot approve a gate in Project B (returns 403).
3. **API Token Security:** Tokens with prefix `slk_` are stored as SHA-256 hashes. Leaked tokens cannot perform gate approvals.
4. **OIDC JIT & Group Mapping:** New SSO users automatically get a Persona and membership based on configured IdP group mappings without admin intervention.
5. **Session & Token Interop:** Both session cookies (web SPA) and Bearer tokens (agents/CI) coexist cleanly in Spring Security filter chain without CSRF interference for tokens.

---

## Tasks

### Task 1: Database Migration `V9__projects.sql` & Project Domain Model
- [x] Create `backend/src/main/resources/db/migration/V9__projects.sql`:
  - Table `project`: `id uuid PRIMARY KEY`, `key varchar(32) NOT NULL UNIQUE`, `name varchar(128) NOT NULL`, `description text`, `default_workflow_template varchar(64) NOT NULL DEFAULT 'standard-approval'`, `archived boolean NOT NULL DEFAULT false`, `created_at timestamptz NOT NULL DEFAULT now()`, `updated_at timestamptz NOT NULL DEFAULT now()`.
  - Insert initial default project: `id = '00000000-0000-0000-0000-000000000001'`, `key = 'DEFAULT'`, `name = 'Standardprojekt'`.
  - Add column `project_id uuid REFERENCES project(id)` to `work_item`, update existing rows to `'00000000-0000-0000-0000-000000000001'`, set NOT NULL.
  - Create table `project_membership`: `id uuid PRIMARY KEY`, `project_id uuid NOT NULL REFERENCES project(id)`, `persona_id varchar(32) NOT NULL REFERENCES persona(id)`, `roles varchar(255) NOT NULL`, `source varchar(32) NOT NULL DEFAULT 'MANUAL'`, `created_at timestamptz NOT NULL DEFAULT now()`, `UNIQUE(project_id, persona_id)`.
  - Populate initial memberships in `DEFAULT` project for all existing personas using their `persona.role`.
  - Create table `project_group_mapping`: `id uuid PRIMARY KEY`, `project_id uuid NOT NULL REFERENCES project(id)`, `idp_group varchar(128) NOT NULL`, `roles varchar(255) NOT NULL`, `UNIQUE(project_id, idp_group)`.
- [x] Create package `de.acme.speclab.project.domain` with `Project`, `ProjectMembership`, and enum `ProjectRole` (`RE, DEV, QA, PO, VIEWER, PROJECT_ADMIN`).
- [x] Create repository interfaces in `de.acme.speclab.project.infrastructure`.
- [x] Write repository unit test `ProjectRepositoryTest` checking project persistence, unique key constraint, and membership queries.

### Task 2: Project Management & Group Mappings (`ProjectService`)
- [x] Implement `ProjectService` in `de.acme.speclab.project.application`:
  - `Project createProject(String key, String name, String description, String creatorPersonaId)`: creates project and assigns creator as `PROJECT_ADMIN` + default roles.
  - `List<Project> listProjectsForPersona(String personaId, boolean isAdmin)`: returns active projects for member, or all for `ORG_ADMIN`.
  - `Optional<Project> findByKey(String key)` and `Optional<Project> findById(UUID id)`.
  - `void addOrUpdateMembership(UUID projectId, String personaId, Set<ProjectRole> roles, String source)`.
  - `void syncIdpGroups(String personaId, Set<String> idpGroups)`: recalculates memberships with `source=GROUP`.
- [x] Unit tests in `ProjectServiceTest` covering membership assignment, group mapping resolution, and project creation.

### Task 3: Project Access Control (`ProjectAccess`) & WorkItem Integration
- [x] Implement `ProjectAccess` component in `de.acme.speclab.project.application`:
  - `boolean canAccess(UUID projectId, String personaId)`: returns true if admin or member.
  - `boolean hasRole(UUID projectId, String personaId, ProjectRole role)`: checks project membership roles.
  - `void checkAccess(UUID projectId, String personaId)`: throws `NotFoundException` (not 403) if unauthorized to prevent enumeration.
- [x] Update `WorkItem` domain entity and `WorkItems` projection:
  - Add `UUID projectId` field, getter, and factory methods.
  - Update `WorkItemRepository` queries to filter by `projectId`.
- [x] Update `WorkItemService` to pass `projectId` on creation and validate project existence.
- [x] Unit tests for `ProjectAccessTest` verifying anti-enumeration 404 behavior and role verification.

### Task 4: Project-Scoped Workflow Gate Verification (`ApprovalService`)
- [x] Refactor `ApprovalService` in `de.acme.speclab.workflow.application`:
  - Inject `ProjectAccess` (or `ProjectService`).
  - Resolve the work item's `projectId`.
  - In `decideApproval`: verify that the approver has the required role within that work item's project, not just globally on their Persona.
  - Fail-closed: if the user has `PO` globally but only `VIEWER` or no membership in the work item's project, throw `DomainRuleViolation("Approver does not have the required role in this project")`.
- [x] Update `ApprovalServiceTest` and `WorkflowApprovalSpoofTest` to test project boundary enforcement:
  - Multi-project scenario: User is PO in Project A, VIEWER in Project B. Approval in Project B is rejected.

### Task 5: API Tokens (Domain, Hashing, Bearer Filter & Approval Protection)
- [x] Create `V10__api_tokens.sql`:
  - Table `api_token`: `id uuid PRIMARY KEY`, `name varchar(128) NOT NULL`, `token_hash varchar(64) NOT NULL UNIQUE`, `owner_persona_id varchar(32) NOT NULL REFERENCES persona(id)`, `project_id uuid REFERENCES project(id)`, `scopes varchar(255) NOT NULL`, `expires_at timestamptz`, `last_used_at timestamptz`, `created_at timestamptz NOT NULL DEFAULT now()`.
- [x] Implement `ApiToken` entity and `ApiTokenService` in `de.acme.speclab.identity`:
  - Generate secure random token with prefix `slk_` (SpecLab Key, e.g. `slk_live_...`).
  - Hash with SHA-256 for storage; return raw token exactly once.
  - Validate allowed scopes (`spec:read`, `spec:write`, `workitem:read`). **Reject** any scope containing `workflow:approve`.
- [x] Implement `ApiTokenAuthenticationFilter` in Spring Security chain:
  - Extracts `Authorization: Bearer slk_...`, validates hash and expiration, updates `last_used_at`.
  - Authenticates `SpeclabPrincipal` marked as `isApiToken = true`.
- [x] Enforce in `ApprovalService`: if `principal.isApiToken()` is true, fail immediately with `DomainRuleViolation("API tokens cannot approve workflow gates; human session required")`.
- [x] Test in `ApiTokenServiceTest` and `ApiTokenSecurityTest`.

### Task 6: OIDC & SSO Integration
- [x] Add `spring-boot-starter-oauth2-client` to `backend/pom.xml`.
- [x] Update `AppUser` entity:
  - Add `auth_source` (`LOCAL` vs `OIDC`), `external_subject`, `external_issuer`.
  - Make `password_hash` nullable for OIDC accounts.
- [x] Implement `JitUserProvisioningService` and `OAuth2AuthenticationSuccessHandler`:
  - On SSO login, read `sub`, `iss`, `email`, `name`, and `groups` claims.
  - Just-in-time: if no `AppUser` matches `(iss, sub)`, create `AppUser` and new `Persona` (with avatar color and role derived from email/groups).
  - Invoke `ProjectService.syncIdpGroups(personaId, groups)`.
  - Establish Spring Session identical to local login.
- [x] Add configuration property `speclab.auth.local-login-enabled`:
  - When `false`, password authentication endpoint `/api/auth/login` rejects requests with 403 Forbidden unless matching emergency admin credentials.
- [x] Integration test with SSO handler & local login toggle in `SsoIntegrationTest`.

### Task 7: REST API for Projects, Memberships & API Tokens
- [x] Create `ProjectController` (`/api/projects`):
  - `GET /api/projects`: list projects accessible to current user.
  - `POST /api/projects`: create project.
  - `GET /api/projects/{id}`: get project details (404 for non-members).
  - `GET/POST/DELETE /api/projects/{id}/members`: list, add, update, remove members.
  - `GET/POST/DELETE /api/projects/{id}/mappings`: list, add, update, remove group mappings.
- [x] Create `ApiTokenController` (`/api/tokens`):
  - `GET /api/tokens`: list own active tokens (masked with tokenPrefix).
  - `POST /api/tokens`: create new token (returns raw token once).
  - `DELETE /api/tokens/{id}`: revoke token.
- [x] Test in `ProjectControllerIntegrationTest` and `ApiTokenIntegrationTest`.

### Task 8: Frontend: Project Context, Header Switcher & View Filtering
- [x] Create `ProjectContext` (`frontend/src/app/ProjectProvider.tsx`):
  - State: `activeProject` (persisted to localStorage), `projects` list from `/api/projects`.
  - Default to first accessible project or `DEFAULT`.
- [x] Add `ProjectSwitcher` dropdown component in `Header.tsx`:
  - Display active project name and key with badge.
  - Switch project updates context and refetches active view data.
- [x] Update `useWorkItems` and Board/My Day/Inbox hooks:
  - Pass `projectId` query param to `/api/work-items`.
  - Empty state when user is not member of any project.
- [x] Tests: `ProjectSwitcher.test.tsx`.

### Task 9: Frontend: Project Management, API Tokens & SSO Login
- [x] Update Login view (`LoginPage.tsx`):
  - Show SSO login provider buttons linking to `/oauth2/authorization/{provider}`.
  - If local login is disabled, hide password form and show emergency admin bypass banner.
- [x] Create Project Management view (`ProjectsPage.tsx`):
  - Projects list and creation modal.
  - Project detail drawer with Members tab and Group Mappings tab.
- [x] Create API Tokens view (`TokensPage.tsx`):
  - Table of personal tokens (name, prefix, scopes, created, expires, last used, revoke action).
  - Modal to create new token with scopes; copy-to-clipboard for raw token.
- [x] Tests: `TokensPage.test.tsx`.

### Task 10: Full End-to-End Verification & Documentation
- [x] Run Spring Modulith module verification: `mvnw test -Dtest=ApplicationModulesTest`.
- [x] Run full backend test suite (`mvnw test`): 429 tests passed, 0 failures.
- [x] Run full frontend test suite (`npm test`): 141 tests in 35 test files passed, 0 failures.
- [x] Build frontend production bundle (`npm run build`): Vite build clean, zero errors.
- [x] Verify all acceptance criteria:
  - Scenario 1: SSO login JIT account creation and group-based project membership.
  - Scenario 2: Fail-closed gate approval check (PO in project A cannot approve in project B).
  - Scenario 3: Non-member gets 404 on foreign project.
  - Scenario 4: Token cannot execute workflow approvals (HTTP 403).
  - Scenario 5: Local login disabled returns 403 on password login for regular users.
- [x] Update `docs/08-operations.md` with OIDC configuration variables (`SPRING_SECURITY_OAUTH2_CLIENT_...`), API token guide, and project administration.
