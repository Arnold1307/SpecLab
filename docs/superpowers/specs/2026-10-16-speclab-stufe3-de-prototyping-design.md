# SpecLab Stufe 3 — De-Prototyping Design

**Date:** 2026-10-16
**Status:** Draft for owner review
**Scope:** Turn SpecLab from a convincing prototype into credible software ("gute Software") in four phases: A) Identity & Security, B) Frontend truth, C) Operations, D) Real Jira integration.

---

## 1. Intent & Why

SpecLab started as a prototype. The owner's goal is twofold — **"Zeigen und Wachsen"**: it must be demoable without apology, and its foundations must hold real users later without being torn out. It is shown from the owner's laptop (local stack); a public URL may come later, so the design supports both, with HTTPS termination left open as a deployment concern.

The domain core is genuinely real: the workflow engine, spec/review/workshop logic, the auditing AI gateway (timeout, retry, per-call audit in `llm_call`), and ~50 backend test classes with Testcontainers. The prototype-ness lives at the edges and in the foundations — identity, integrations, seeds, operations — not in the center. This project removes that fake perimeter; it does **not** rewrite the engine.

An audit (backend, frontend, infrastructure, 2026-10-16) produced the inventory in §2.

## 2. Current-State Inventory (audit summary)

**Identity & security (Phase A targets)**
- No authentication at all: no `spring-boot-starter-security` dependency; identity is the self-asserted `X-Persona` header (`persona/api/PersonaFilter.java:32-41`), chosen in a frontend header dropdown persisted in localStorage with fallback `'lena'` (`frontend/src/app/PersonaProvider.tsx:6-12`).
- Workflow API additionally accepts `personaId` from request body/query, overriding even the header (`workflow/api/WorkflowController.java:84-87,116-118,126-128`) — approval spoofing is double possible.
- `POST /api/demo/reset` runs `flyway.clean(); flyway.migrate()` unauthenticated (`demo/api/DemoController.java:32-37`) with `clean-disabled: false` (`application.yml:12`).
- Inbound Jira sync endpoint accepts unsigned JSON that can advance workflows (`WorkflowController.java:134-152`).
- Roles RE/DEV/QA/PO exist and are enforced domain-side, but on spoofable identity.

**Simulated externals (Phase D targets)**
- Jira/GitLab/Confluence adapters are all demo-table `@Component`s with no profile seam (`integration/infrastructure/DemoTicketAdapter.java`, `DemoWikiAdapter.java`, `DemoRepoAdapter.java`).
- `WorkflowJiraSyncService` writes "Jira status" into `demo_jira_ticket`.

**Data & config hygiene (Phase C targets)**
- Demo seeds (personas, 22 work items, fake tickets/wiki/MRs, 318-line workflow seed) are regular migrations `V2__demo_seed.sql` / `V5__demo_workflow_seed.sql` and run in every environment; tests assert exact seed counts.
- Hardcoded DB credentials (`application.yml:6-7`, `docker-compose.yml:5-7`); no profiles; no fail-fast on missing `ANTHROPIC_API_KEY` (default string `missing`).
- Compose has no DB volume (every `docker compose down` wipes data), no restart policies, backend port published directly, no healthchecks. Backend Dockerfile runs as root, `COPY . .` kills layer caching, no `.dockerignore` anywhere.
- No CI (GitHub repo exists, zero pipelines). No Actuator/metrics/health. Nginx lacks cache/security headers.

**AI mode (Phase B/C targets)**
- Three conflicting definitions of "scripted": `AiConfig` checks provider+key+client, other services check only the provider string. Without an API key the system silently falls back to canned answers with only a `log.warn`. `ScriptedLlmGateway` keys off ticket `PROJ-347`.

**Frontend truth (Phase B targets)**
- Playwright E2E suite tests a UI that no longer exists; all 4 tests fail, which also deactivates the only a11y gate (axe-core).
- `schema.d.ts` is stale (missing all Stufe-2 endpoints); hand-typed stage literals; board filters check stage values that don't exist in the backend enum (`AcceptancesPage.tsx:140`), so the acceptances view shows fabricated placeholder cards (`AcceptancesTab.tsx:73-83`).
- Fake content in product UI: hardcoded "Mit JIRA abgeglichen vor 2 Min." (`BoardPage.tsx:78`), `PROJ-347` defaults, release flow with `Thread.sleep` simulation and a mock commit SHA written through a product endpoint (`ReleaseService.java:73`).
- Error states are presented as "empty" (`SpecTab.tsx:61-68` and siblings); several pages have no error branch at all; many `mutateAsync` handlers without catch.
- Two-to-three parallel approval UIs/backends coexist (ReviewTab/ApprovalCard vs WorkflowBoard/ApprovalModal vs `/api/specs/{id}/gate1-approvals`); built+tested workflow components are orphaned (never routed: `WorkflowStatus`, `WorkflowTimeline`, `TemplateSelector`).
- N+1 fetching per card (`AcceptancesPage.tsx:22-25`), global invalidate-hammer after mutations, POST-on-mount in `WorkshopTab.tsx:21-23`.

**Deliberately kept (genuine features)**
- Demo mode as a product feature: seeded data, scripted AI, reset — legitimate when confined to the `demo` profile and labeled.
- Workshop/typewriter UX, dnd board with keyboard support, skip links, Testcontainers setup, k6 load test (to be wired into CI).

## 3. Goals

1. **Real identity:** every action is attributable to a logged-in account; approvals and resets cannot be spoofed by clients.
2. **Credible demo:** nothing on screen is a lie — displayed freshness, statuses, and results are backend-backed or explicitly labeled "Demo".
3. **Safe operations:** no destructive endpoint outside the demo profile; no data loss on `docker compose down`; secrets only via environment.
4. **Automated quality floor:** CI runs backend tests, frontend tests/lint, and a green E2E + a11y suite on every push/PR.
5. **Real Jira seam:** outbound status sync and inbound status polling against a live Jira Cloud sandbox, switchable by profile without code changes.

## 4. Non-goals

- External identity providers (OIDC/SSO), multi-tenancy, registration flows.
- Real GitLab/Confluence integrations (demo adapters stay, profile-gated and labeled).
- Roadmap items beyond A–D: analytics, real-time collaboration, full-text search, notifications/mail/Slack, Kubernetes, Redis.
- Rewriting or replacing the workflow engine, domain layer, or AI audit layer.
- UI redesign. Same screens, honest data.

## 5. Anti-goals

- Making the demo *harder* to run than today (`compose up` must stay one command).
- Locking the app down so far that showing it requires admin surgery per session.
- Mocks that remain invisible in a production profile ("fake but looks real" is the failure mode this whole project exists to remove).
- Big-bang rewrites of working, tested modules under the banner of cleanup.

## 6. Decisions

### 6.1 Agreed with the owner

- De-prototype the project end-to-end, ordered A → B → C → D.
- **Login against the application's own PostgreSQL database** — username/password accounts, no external identity provider.
- **Live Jira Cloud integration is in scope**, writes go to a **sandbox project** approved for demo/test traffic.
- Jira is the only real integration for now; GitLab/Confluence remain demo adapters behind the demo profile.
- Demoing happens from the laptop first; public hosting may follow.

### 6.2 Design calls (mine, overridable)

**A — Identity & Security**
- Spring Security with **server-side sessions** in a cookie (HttpOnly, SameSite=Lax), not JWT — single modular monolith behind nginx; sessions are simpler, revocable, and a later switch to OIDC does not lose anything. Session state persists via Spring Session backed by Postgres so restarts don't log everyone out mid-demo.
- **BCrypt** password hashing.
- New table `app_users` (id, username unique, password_hash, persona_id FK, `admin` flag, enabled) with 1:1 link to the existing persona. **Personas stay the domain identity** — all existing FKs (approvals, reviews, workflow decisions) are untouched. `X-Persona` header and the `personaId` request overrides are deleted; `CurrentPersona` resolves from the session only.
- **ADMIN is an account-level authority on `app_users`, not a value of the domain `Role` enum** (M). `Role` stays RE/DEV/QA/PO so `ApprovalService`'s fail-closed mapping, inbox/responsibility logic, and the generated OpenAPI enum are unaffected. An ADMIN user still acts under their persona's domain role for approvals and never bypasses a domain gate; ADMIN only unlocks account management and (demo-profile) reset.
- Login/logout/`/api/me` endpoints; frontend shows a login page; the persona dropdown in the header disappears; the sidebar/user chip shows the logged-in persona.
- Accounts are created by ADMIN users (endpoint + minimal admin UI). In the `demo` profile, Flyway seeds the four known personas with fixed, documented passwords so demos start instantly.
- **First account in a non-demo install** (M): on startup, if `app_users` is empty and the demo profile is off, an optional bootstrap env triple (`SPECLAB_BOOTSTRAP_ADMIN_USERNAME/PASSWORD`, plus persona key) creates the first ADMIN. Env vars are otherwise not required — this is the only bootstrap path besides a demo install; absent both, the app starts and points at a "no accounts yet" setup screen.
- CSRF: enabled with cookie/session defaults (SPA uses same-origin calls through nginx).
- `POST /api/demo/reset`: only active when the `demo` profile is on **and** requires ADMIN. `flyway.clean-disabled: true` globally.
- Inbound Jira sync endpoint: requires an HMAC-SHA256 signature header with secret from env (used in Phase D; before D it stays profile-gated off).

**B — Frontend truth**
- Regenerate `schema.d.ts` from the running backend (`npm run api:gen`) and delete hand-typed stage literals; client stage/type values derive from the generated schema.
- Rewrite `frontend/e2e/` against the real UI (login included) and make axe-core run again; add axe via vitest/jsdom as a second net.
- Remove fabricated content from product paths: JIRA-freshness label, `PROJ-347` defaults, invented acceptance cards, mock commit SHA (`release` writes `null` until real deploy paths exist; demo profile may label simulated values clearly).
- Every page/tab distinguishes loading / error / empty; `mutateAsync` handlers get visible error feedback; N+1 and invalidate-hammer fixed with targeted query keys.
- **Approval unification:** the workflow engine is the single source of truth for approvals. Because today only the legacy review/approval path emits `SpecApproved`/`ChangesRequested` (which drive the board stage via `SpecLifecycleListener`) while the workflow engine records decisions without touching feature lifecycle, the engine's gate pass/rejection **gains an event bridge**: workflow stage outcomes publish the equivalent `SpecApproved`/`ChangesRequested` events so board lifecycle keeps working (M; this is the honest reading of "engine is truth", option "read-model re-derivation" rejected as it changes board semantics). The legacy approval **write** endpoints return 410 Gone after Phase B — an unsurfaced-but-live second ledger would keep the spoofable-approval hole open. Read-only legacy endpoints (history views) may remain. ReviewTab's approval card is replaced by the workflow `ApprovalModal`; `gate1-approvals` UI path likewise. Test churn in review/approval test classes is accepted scope of Phase B.
- Orphaned workflow components are wired in where they belong (status/timeline on the work-item view, template selector in workflow board creation) or deleted — dead code with tests but no route must not linger.

**C — Operations**
- Flyway **locations split**: core schema in `db/migration`, demo seeds moved to `db/demo` loaded only under the `demo` profile. Tests that depend on seed data use the demo profile or explicit fixtures.
- Compose: named volume for Postgres, `restart: unless-stopped`, backend `expose` only (nginx is the single published port), healthchecks via Actuator liveness/readiness.
- All credentials via environment variables with **fail-fast** on missing required values (DB, ANTHROPIC key); no defaults that fake success.
- Dockerfiles: non-root user, dependency-layer caching (copy `pom.xml`/`package.json` first), `.dockerignore` for both apps.
- **GitHub Actions CI arrives in Phase A, not C** (M): a minimal workflow (backend `mvnw verify` with Testcontainers, frontend lint + vitest + build) lands with Phase A and grows — E2E/axe joins in Phase B, image-build/ops checks in Phase C. k6 load test stays manual for now. Heavy jobs run on PRs and pushes to `main` with path filters and concurrency cancellation to spare runner minutes (private/free-plan safety, M).
- **Each phase is a mergeable increment:** one branch + PR per phase into `main`, demoable on its own; Phase A is where `X-Persona` dies, so its PR includes migrating the ~100 header usages in the backend test files and the k6 script to authenticated calls.
- Single authoritative AI-mode source: one `AiStatus` bean; `/api/me` or a status endpoint exposes live mode; scripted fallback is only reachable under the `demo` profile and is labeled in the UI; production profile without key → startup failure.
- Nginx: cache headers for hashed assets, basic security headers (X-Frame-Options, Referrer-Policy, nosniff). HTTPS termination deferred to the deployment where a public URL exists.
- Actuator endpoints (health, info, metrics) enabled, bound to the internal network only.

**D — Real Jira**
- Real `TicketSystem` implementation against **Jira Cloud REST API v3**, Basic auth (email + API token from env). Selected via `@Profile`/`@ConditionalOnProperty` — demo adapters and real adapter never coexist.
- The owner confirmed a **sandbox project exists** in the `papplicde` Jira Cloud site and may receive demo/test writes. Site URL, project key, and credentials are environment configuration supplied at setup, never committed; the fresh (post-revocation) token arrives out-of-band.
- **Status-name alignment** (M): the sandbox's Jira workflow gets customized to carry the statuses the built-in templates already sync to ("To Do", "In Review", "Done"); templates are not reshaped. If the owner cannot edit the sandbox workflow, the fallback is mapping config per project — same seam either way.
- Outbound: workflow stage transitions map to Jira transitions by configured mapping (project-key + status→transition-id resolution cached from `/transitions`), with retry and an error log visible in the workflow audit trail instead of silent swallowing.
- Inbound: **polling** (configurable interval, delta by `updated` field) is the primary path — laptop demos have no public URL for webhooks; the HMAC webhook endpoint remains available for hosted instances. **Policy** (M): forward-only — an inbound Jira status that maps to a stage the engine wouldn't legally allow (including stages sharing one status, first-in-list ambiguity) is surfaced in SpecLab as a noted divergence, never force-applied. §6.3-D's "picked up and shown" means exactly this visible divergence state, not silent application.
- **Write scope toward Jira: link-only** (decided by owner, 2026-10-17). SpecLab syncs status only for tickets explicitly linked to a feature; it never creates issues in Jira. Issue creation is a possible later increment, not part of A–D.
- **Status: approved by owner 2026-10-17.** Implementation plans per phase follow (`writing-plans`).
- Credentials handling: the API token that appeared in the owner chat must be **revoked at Atlassian** and replaced; the new token is provided via environment/config, never committed, never echoed into logs.
- `AskCode` repo search and wiki stay demo-profile adapters, explicitly labeled.

### 6.3 Phase acceptance criteria

- **A:** An unauthenticated client gets 401 on every API route; approvals recorded under a persona are impossible to file as another persona; `demo/reset` 404s or 403s outside the demo profile; existing domain tests pass unchanged.
- **B:** CI E2E suite green including axe; no UI string asserts backend state the backend doesn't provide; `schema.d.ts` regenerated and hand-typed stage literals gone.
- **C:** `docker compose down && up` preserves data; fresh prod-profile startup without demo env vars fails fast with a readable error; pipeline green on a clean PR.
- **D:** Status change in SpecLab appears on the real sandbox ticket within the poll interval; a manual transition in Jira is picked up and shown in SpecLab; killing the token/Jira network yields visible degraded state, no silent failure.

## 7. Left to the builder

- Session persistence specifics (Spring Session JDBC schema, cookie name, timeout/remember-me policy).
- Account-management UX details (admin list page, password change, disabling users).
- The exact Jira transition-mapping configuration format (per-project JSON vs admin-editable) and polling backoff/rate-limit handling.
- Concrete UI information architecture for merging the legacy review approval path into the workflow approval flow.
- Test migration strategy for seed-count-dependent tests (fixtures vs demo-profile Testcontainers).
- Ordering inside each phase into a task plan (this document is the input for `writing-plans`, one plan per phase).

## 8. Risks & Notes

- **Leaked credential:** an Atlassian API token was pasted into the project chat during scoping. It must be revoked before Phase D starts; Phase D begins with a fresh token supplied out-of-band.
- SSE (`/api/events`) + server sessions: single instance makes this trivial; revisit only if scaling (non-goal).
- Seed-dependent tests are the most fragile migration in Phase C; budget a dedicated task.
- Demo ergonomics: login must stay one click for demos (seeded account, browser remembers session) — if any step threatens that, treat it as a defect against the anti-goals, not a necessary evil.
