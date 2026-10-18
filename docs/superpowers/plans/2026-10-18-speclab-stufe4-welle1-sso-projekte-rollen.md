# Stufe 4 Welle 1 — SSO, Projekte & Rollen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Transform SpecLab from a single-team silo into an enterprise-ready, multi-project platform with OIDC/SSO company login, project boundaries, project-scoped roles for domain gates, and personal/service API tokens for agents and CI pipelines.

**Architecture:**
- **New Modulith module `project`**: Encapsulates `Project`, `ProjectMembership`, and `ProjectGroupMapping`. Exposes a clear interface (`Projects`, `ProjectAccess`) for project lookup and access control.
- **WorkItem Project Scoping**: `WorkItem` references `project_id`. All existing items are migrated to `DEFAULT`. Queries for boards, inbox, and my-day filter by active project. Unassigned projects return HTTP 404 (non-enumerable).
- **Project-Scoped Gates**: `ApprovalService` verifies roles against `ProjectMembership.roles` for the work item's project (fail-closed: no membership or role mismatch = 403 / DomainRuleViolation).
- **Identity & SSO (OIDC)**: `app_users` gets `auth_source` (`LOCAL` vs. `OIDC`). Spring Security `oauth2Login` alongside form login. Just-in-time (JIT) provisioning creates an `app_user` and linked `Persona` on first SSO login, mapping IdP `groups` claims to project roles. `speclab.auth.local.enabled` can disable password login in production while preserving a break-glass admin.
- **API Tokens**: Table `api_token` stores SHA-256 hashes of `slk_` tokens. Bearer token filter authenticates agents and CI scripts. **Critical invariant:** API tokens are strictly prohibited from approving workflow gates (`workflow:approve` is never granted to a token; approval requires a human session).

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Security 7 (`spring-boot-starter-oauth2-client`), Spring Session JDBC, Spring Modulith, Flyway 11, PostgreSQL 17, React 19, TypeScript, Tailwind CSS, Lucide icons, Vitest.

**Spec:** `docs/superpowers/specs/2026-10-17-speclab-stufe4-sso-projekte-rollen-design.md`.

---

## Global Constraints

- **Single Branch & Clean Commits:** All work is done on branch `feature/stufe4-welle1-sso-projekte-rollen`.
- **Modulith Boundaries:** `feature`, `workflow`, and `identity` modules interact with `project` via explicit Spring service interfaces. No cyclic dependencies (`mvnw test` passes `ApplicationModules.of(SpeclabApplication.class).verify()`).
- **Fail-Closed Permissions:** Project access checks return 404 for non-members (preventing project name enumeration). Approvals fail closed if the user lacks the specific project role.
- **Human-Only Approvals:** Gates cannot be passed using API tokens. Tokens calling `/workflow/approve` receive 403.
- **Demo Works Out-of-the-Box:** The `demo` profile provides 3 sample projects ("Kfz-Schaden", "Vertragsportal", "Plattform") with predefined memberships and mock OIDC / demo personas without external IdP requirements.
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
- [ ] Create `backend/src/main/resources/db/migration/V9__projects.sql`:
  - Table `project`: `id uuid PRIMARY KEY`, `key varchar(32) NOT NULL UNIQUE`, `name varchar(128) NOT NULL`, `description text`, `default_workflow_template varchar(64) NOT NULL DEFAULT 'standard-approval'`, `archived boolean NOT NULL DEFAULT false`, `created_at timestamptz NOT NULL DEFAULT now()`, `updated_at timestamptz NOT NULL DEFAULT now()`.
  - Insert initial default project: `id = '00000000-0000-0000-0000-000000000001'`, `key = 'DEFAULT'`, `name = 'Standardprojekt'`.
  - Add column `project_id uuid REFERENCES project(id)` to `work_item`, update existing rows to `'00000000-0000-0000-0000-000000000001'`, set NOT NULL.
  - Create table `project_membership`: `id uuid PRIMARY KEY`, `project_id uuid NOT NULL REFERENCES project(id)`, `persona_id varchar(32) NOT NULL REFERENCES persona(id)`, `roles varchar(255) NOT NULL`, `source varchar(32) NOT NULL DEFAULT 'MANUAL'`, `created_at timestamptz NOT NULL DEFAULT now()`, `UNIQUE(project_id, persona_id)`.
  - Populate initial memberships in `DEFAULT` project for all existing personas using their `persona.role`.
  - Create table `project_group_mapping`: `id uuid PRIMARY KEY`, `project_id uuid NOT NULL REFERENCES project(id)`, `idp_group varchar(128) NOT NULL`, `roles varchar(255) NOT NULL`, `UNIQUE(project_id, idp_group)`.
- [ ] Create package `de.acme.speclab.project.domain` with `Project`, `ProjectMembership`, and enum `ProjectRole` (`RE, DEV, QA, PO, VIEWER, PROJECT_ADMIN`).
- [ ] Create repository interfaces in `de.acme.speclab.project.infrastructure`.
- [ ] Write repository unit test `ProjectRepositoryTest` checking project persistence, unique key constraint, and membership queries.

### Task 2: Project Management & Group Mappings (`ProjectService`)
- [ ] Implement `ProjectService` in `de.acme.speclab.project.application`:
  - `Project createProject(String key, String name, String description, String creatorPersonaId)`: creates project and assigns creator as `PROJECT_ADMIN` + default roles.
  - `List<Project> listProjectsForPersona(String personaId, boolean isAdmin)`: returns active projects for member, or all for `ORG_ADMIN`.
  - `Optional<Project> findByKey(String key)` and `Optional<Project> findById(UUID id)`.
  - `void addOrUpdateMembership(UUID projectId, String personaId, Set<ProjectRole> roles, String source)`.
  - `void syncIdpGroups(String personaId, Set<String> idpGroups)`: recalculates memberships with `source=GROUP`.
- [ ] Unit tests in `ProjectServiceTest` covering membership assignment, group mapping resolution, and project creation.

### Task 3: Project Access Control (`ProjectAccess`) & WorkItem Integration
- [ ] Implement `ProjectAccess` component in `de.acme.speclab.project.application`:
  - `boolean canAccess(UUID projectId, String personaId)`: returns true if admin or member.
  - `boolean hasRole(UUID projectId, String personaId, ProjectRole role)`: checks project membership roles.
  - `void checkAccess(UUID projectId, String personaId)`: throws `NotFoundException` (not 403) if unauthorized to prevent enumeration.
- [ ] Update `WorkItem` domain entity and `WorkItems` projection:
  - Add `UUID projectId` field, getter, and factory methods.
  - Update `WorkItemRepository` queries to filter by `projectId`.
- [ ] Update `WorkItemService` to pass `projectId` on creation and validate project existence.
- [ ] Unit tests for `ProjectAccessTest` verifying anti-enumeration 404 behavior and role verification.

### Task 4: Project-Scoped Workflow Gate Verification (`ApprovalService`)
- [ ] Refactor `ApprovalService` in `de.acme.speclab.workflow.application`:
  - Inject `ProjectAccess` (or `ProjectService`).
  - Resolve the work item's `projectId`.
  - In `decideApproval`: verify that the approver has the required role within that work item's project, not just globally on their Persona.
  - Fail-closed: if the user has `PO` globally but only `VIEWER` or no membership in the work item's project, throw `DomainRuleViolation("Approver does not have the required role in this project")`.
- [ ] Update `ApprovalServiceTest` and `WorkflowApprovalSpoofTest` to test project boundary enforcement:
  - Multi-project scenario: User is PO in Project A, VIEWER in Project B. Approval in Project B is rejected.

### Task 5: API Tokens (Domain, Hashing, Bearer Filter & Approval Protection)
- [ ] Create `V10__api_tokens.sql`:
  - Table `api_token`: `id uuid PRIMARY KEY`, `name varchar(128) NOT NULL`, `token_hash varchar(64) NOT NULL UNIQUE`, `owner_persona_id varchar(32) NOT NULL REFERENCES persona(id)`, `project_id uuid REFERENCES project(id)`, `scopes varchar(255) NOT NULL`, `expires_at timestamptz`, `last_used_at timestamptz`, `created_at timestamptz NOT NULL DEFAULT now()`.
- [ ] Implement `ApiToken` entity and `ApiTokenService` in `de.acme.speclab.identity`:
  - Generate secure random token with prefix `slk_` (SpecLab Key, e.g. `slk_live_...`).
  - Hash with SHA-256 for storage; return raw token exactly once.
  - Validate allowed scopes (`spec:read`, `spec:write`, `workitem:read`). **Reject** any scope containing `workflow:approve`.
- [ ] Implement `ApiTokenAuthenticationFilter` in Spring Security chain:
  - Extracts `Authorization: Bearer slk_...`, validates hash and expiration, updates `last_used_at`.
  - Authenticates `SpeclabPrincipal` marked as `isApiToken = true`.
- [ ] Enforce in `ApprovalService`: if `principal.isApiToken()` is true, fail immediately with `DomainRuleViolation("API tokens cannot approve workflow gates; human session required")`.
- [ ] Test in `ApiTokenServiceTest` and `ApiTokenSecurityTest`.

### Task 6: OIDC & SSO Integration
- [ ] Add `spring-boot-starter-oauth2-client` to `backend/pom.xml`.
- [ ] Update `AppUser` entity:
  - Add `auth_source` (`LOCAL` vs `OIDC`), `external_subject`, `external_issuer`.
  - Make `password_hash` nullable for OIDC accounts.
- [ ] Implement `CustomOidcUserService` and `OidcSuccessHandler`:
  - On SSO login, read `sub`, `iss`, `email`, `name`, and `groups` claims.
  - Just-in-time: if no `AppUser` matches `(iss, sub)`, create `AppUser` and new `Persona` (with avatar color and role derived from email/groups).
  - Invoke `ProjectService.syncIdpGroups(personaId, groups)`.
  - Establish Spring Session identical to local login.
- [ ] Add configuration property `speclab.auth.local.enabled`:
  - When `false`, password authentication endpoint `/api/auth/login` rejects requests unless matching break-glass admin credentials.
- [ ] Integration test with mock OIDC server (`OidcLoginTest`).

### Task 7: REST API for Projects, Memberships & API Tokens
- [ ] Create `ProjectController` (`/api/projects`):
  - `GET /api/projects`: list projects accessible to current user.
  - `POST /api/projects`: create project (requires `PROJECT_CREATOR` or `ORG_ADMIN`).
  - `GET /api/projects/{key}`: get project details (404 for non-members).
  - `PUT /api/projects/{key}`: update project settings (requires `PROJECT_ADMIN`).
- [ ] Create `ProjectMembershipController` (`/api/projects/{key}/members`):
  - `GET /api/projects/{key}/members`: list members and roles.
  - `POST /api/projects/{key}/members`: add member or update roles.
  - `DELETE /api/projects/{key}/members/{personaId}`: remove member.
  - `GET /api/projects/{key}/group-mappings`: list IdP group mappings.
  - `POST /api/projects/{key}/group-mappings`: add/update group mapping.
- [ ] Create `ApiTokenController` (`/api/profile/tokens`):
  - `GET /api/profile/tokens`: list own active tokens (masked).
  - `POST /api/profile/tokens`: create new token (returns raw token once).
  - `DELETE /api/profile/tokens/{id}`: revoke token.
- [ ] Test in `ProjectApiTest` and `ApiTokenApiTest`.

### Task 8: Demo Seed & Multi-Project Configuration for `demo` Profile
- [ ] Update `DemoSeedRunner` in `de.acme.speclab.seed`:
  - Create 3 distinct projects:
    1. `KFZ` ("Kfz-Schadenservice", default workflow `standard-approval`)
    2. `VERTRAG` ("Vertragsportal", default workflow `fast-track`)
    3. `PLATTFORM` ("Kern-Plattform", default workflow `security-review`)
  - Assign demo personas with varying roles:
    - Sarah: RE in `KFZ`, VIEWER in `VERTRAG`.
    - Paul: PO in `KFZ`, PO in `VERTRAG`.
    - Tom: DEV in `KFZ`, DEV in `PLATTFORM`.
    - Elena: QA in `KFZ` and `VERTRAG`.
    - Alex (Admin): `PROJECT_ADMIN` in all.
  - Distribute demo work items across the three projects.
- [ ] Verify clean startup in demo profile via `DemoDataTest`.

### Task 9: Frontend: Project Context, Header Switcher & View Filtering
- [ ] Create `ProjectContext` (`frontend/src/features/projects/ProjectContext.tsx`):
  - State: `activeProject` (persisted to localStorage), `projects` list from `/api/projects`.
  - Default to first accessible project or `DEFAULT`.
- [ ] Add `ProjectSwitcher` dropdown component in [`Header.tsx`](file:///C:/Develop/Arnold/SpecLab/frontend/src/app/Header.tsx):
  - Display active project key and name.
  - Switch project updates context and refetches active view data.
- [ ] Update `useWorkItems` and Board/My Day/Inbox hooks:
  - Pass `projectId` query param to `/api/work-items`.
  - Empty state when user is not member of any project: "Du bist keinem Projekt zugewiesen — wende dich an einen Administrator".
- [ ] Tests: `ProjectSwitcher.test.tsx`, `ProjectContext.test.tsx`.

### Task 10: Frontend: Project Settings, API Token Management & SSO Login Button
- [ ] Update Login view ([`LoginView.tsx`](file:///C:/Develop/Arnold/SpecLab/frontend/src/features/auth/LoginView.tsx)):
  - Show "Mit Firmenkonto anmelden" button linking to `/oauth2/authorization/oidc` if OIDC is configured.
  - Hide local form if `speclab.auth.local.enabled=false`.
- [ ] Create Project Settings view (`frontend/src/features/projects/ProjectSettingsView.tsx`):
  - Members tab: view members, edit roles (RE, DEV, QA, PO, VIEWER, ADMIN).
  - Group Mappings tab: map IdP groups to project roles.
- [ ] Create API Tokens view in User Profile (`frontend/src/features/profile/ApiTokensView.tsx`):
  - Table of personal tokens (name, created, expires, last used, revoke action).
  - Modal to create new token with scopes; copy-to-clipboard for raw token.
- [ ] Tests: `ProjectSettingsView.test.tsx`, `ApiTokensView.test.tsx`.

### Task 11: End-to-End Verification, Security Spoof Tests & Documentation
- [ ] Run Spring Modulith module verification: `mvnw test -Dtest=ApplicationModulesTest`.
- [ ] Run full backend test suite (`mvnw test`) and frontend test suite (`npx vitest run`).
- [ ] Verify all acceptance criteria from the spec:
  - Scenario 1: SSO login JIT account creation and group-based project membership.
  - Scenario 2: Fail-closed gate approval check (PO in project A cannot approve in project B).
  - Scenario 3: Non-member gets 404 on foreign project.
  - Scenario 4: Token cannot execute workflow approvals (HTTP 403).
  - Scenario 5: Local login disabled returns 401 on password login.
- [ ] Update [`docs/08-operations.md`](file:///C:/Develop/Arnold/SpecLab/docs/08-operations.md) with OIDC configuration variables (`SPRING_SECURITY_OAUTH2_CLIENT_...`), API token guide, and project administration.
