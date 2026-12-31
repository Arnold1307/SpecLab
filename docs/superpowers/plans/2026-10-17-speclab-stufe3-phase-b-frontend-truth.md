# SpecLab Stufe 3 — Phase B: Frontend Truth Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eliminate every prototype lie in the UI and approval flow: unify all approvals on the workflow engine with a domain event bridge (`SpecApproved` / `ChangesRequested`), return `410 Gone` on legacy approval write endpoints, fix all 31 TypeScript build errors so `npm run build` succeeds, wire or remove orphaned workflow components, remove fabricated UI data and N+1 queries, and verify accessibility + end-to-end flows with Vitest (`axe-core`) and Playwright (`@axe-core/playwright`).

**Architecture:**
- **Single Approval Truth:** `de.acme.speclab.workflow.application.ApprovalService` becomes the sole write path for approvals (`POST /api/features/{featureId}/workflow/approve`). When a workflow gate is met (`Decision.APPROVED` and `gate.met()`) or rejected (`Decision.REJECTED`), `ApprovalService` bridges to the feature/spec lifecycle by publishing `SpecApproved` or `ChangesRequested`. Legacy approval write endpoints (`POST /api/specs/{vid}/approvals` and `POST /api/specs/{specId}/gate1-approvals`) return `410 Gone`.
- **Honest Release & UI State:** `ReleaseService.releaseToProduction` no longer writes a fake `"abcd1234"` commit SHA. Hardcoded UI lies (`"Mit JIRA abgeglichen vor 2 Min."`, `'PROJ-347'` default keys, fabricated `pending-${specId}` acceptance cards, fabricated client-side `Release` objects) and the `AcceptancesPage` N+1 query cascade are replaced with honest server-backed state and `EmptyState` / `Skeleton` / error banners.
- **Orphaned Workflow Components Wired:** `WorkflowStatus`, `WorkflowTimeline`, `TemplateSelector`, and `ApprovalModal` are reconciled with the backend `WorkflowViews` / `WorkflowDtos` contracts and mounted in `ReviewTab`, `OverviewTab`, and `WorkflowBoardPage`.
- **Build & A11y Gates:** `frontend` `tsc -b && vite build` compiles with 0 errors; Vitest runs `axe-core` assertions in jsdom; Playwright E2E (`stufe1.spec.ts`, `stufe2.spec.ts`) logs in via real session auth and passes with 0 serious/critical axe violations.

**Tech Stack:** Java 25, Spring Boot 4.1.1, JUnit 5, React 19, TypeScript 5.8, Vite, TanStack Query v5, Vitest, Testing Library, `axe-core`, Playwright (`@axe-core/playwright`).

**Design Spec Reference:** `docs/superpowers/specs/2026-10-16-speclab-stufe3-de-prototyping-design.md` (§2, §6.2 B, §6.3 Phase B)

---

### Task 1: Backend Approval Unification, Event Bridge & Honest Release State

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/workflow/application/ApprovalService.java`
- Modify: `backend/src/main/java/de/acme/speclab/workflow/application/WorkflowEventListener.java`
- Modify: `backend/src/main/java/de/acme/speclab/feature/application/SpecLifecycleListener.java`
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/ReviewOutcomeListener.java`
- Modify: `backend/src/main/java/de/acme/speclab/review/api/ReviewController.java`
- Modify: `backend/src/main/java/de/acme/speclab/approval/api/ApprovalController.java`
- Modify: `backend/src/main/java/de/acme/speclab/release/application/ReleaseService.java`
- Modify: `backend/src/main/java/de/acme/speclab/release/application/DemoSimulationService.java`
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/test/java/de/acme/speclab/workflow/application/WorkflowEventListenerFlagOffTest.java`
- Modify: `backend/src/test/java/de/acme/speclab/review/ReviewFlowTest.java`
- Modify: `backend/src/test/java/de/acme/speclab/release/ReleaseRepositoryTest.java`

- [x] **Step 1: Write failing tests for legacy `410 Gone` endpoints, workflow approval event bridge, and honest release SHA**
  - Update `ReviewFlowTest.java`:
    - Assert that `POST /api/specs/{vid}/approvals` returns `410 Gone`.
    - Assert that `POST /api/specs/{vid}/gate1-approvals` returns `410 Gone`.
    - Test that approving `PROJ-347` via `POST /api/features/PROJ-347/workflow/approve` as `tom` (`APPROVED`) and `paul` (`APPROVED`) transitions the `SpecVersion` to `APPROVED` and the `WorkItem` to `Stage.IMPLEMENTATION` (with ticket status `In Progress`).
    - Test that rejecting `PROJ-347` via `POST /api/features/PROJ-347/workflow/approve` as `tom` (`REJECTED`, comment `"Retry-Grenze fehlt"`) transitions the `WorkItem` back to `Stage.DRAFT`, creates `SpecVersion` `versionNo == 2` (`DRAFT`), and records `previousChangeRequest` on `GET /api/specs/{v2}/review`.
  - Add a test in `ReleaseRepositoryTest.java` (or a new test method) verifying that `ReleaseService.releaseToProduction` sets `status` to `PRODUCTION` and leaves `mergeCommitSha` as `null` (not `"abcd1234"`).

- [x] **Step 2: Implement the workflow approval event bridge & `410 Gone` legacy endpoints**
  - In `de.acme.speclab.workflow.application.ApprovalService`:
    - Inject `Specs` (`de.acme.speclab.spec.Specs`) and `ApplicationEventPublisher`.
    - In `recordApproval(UUID workflowInstanceId, String personaId, Decision decision, String comment)`:
      - Require non-blank comment when `decision == Decision.REJECTED` (`if (decision == Decision.REJECTED && (comment == null || comment.isBlank())) throw new DomainRuleViolation("Bitte kurz beschreiben, was geändert werden soll.");`).
      - After saving the decision and computing `ApprovalGateStatus gate = gateStatus(instance, stage)`:
        - Look up `UUID latestSpecId = specs.latestFor(instance.getWorkItemId()).map(Specs.SpecSummary::id).orElse(null);`
        - If `decision == Decision.REJECTED`: publish `new ChangesRequested(instance.getWorkItemId(), latestSpecId, personaId, comment.strip())`.
        - Else if `decision == Decision.APPROVED && gate.met()`: publish `new SpecApproved(instance.getWorkItemId(), latestSpecId)`.
  - In `de.acme.speclab.spec.application.ReviewOutcomeListener`:
    - If `e.specVersionId() == null`, return early in `on(SpecApproved)` and `on(ChangesRequested)` so standalone workflow tests without `SpecVersion` rows do not fail.
  - In `de.acme.speclab.feature.application.SpecLifecycleListener`:
    - In `on(SpecApproved)` and `on(ChangesRequested)`, check if the `WorkItem` is currently in `Stage.APPROVAL` before calling `stages.systemMove(...)` (so standalone workflow tests whose `WorkItem`s are in `Stage.DRAFT` are unaffected, while real submitted specs in `Stage.APPROVAL` move to `Stage.IMPLEMENTATION` or `Stage.DRAFT`).
  - In `de.acme.speclab.workflow.application.WorkflowEventListener`:
    - When `onSpecSubmitted(SpecSubmitted event)` runs and `autoApprove` is true: if the workflow instance is currently paused for rejection (`workflow.isPausedForRejection(id)`), call `workflow.resubmit(id)` inside `newTransaction` so re-submitting a revised spec (`v2`) automatically unpauses the workflow gate; otherwise run the normal `autoTransition`.
  - In `backend/src/main/resources/application.yml`:
    - Set `workflow.auto-approve: true` by default so `SpecSubmitted` moves newly created `standard-approval` instances from `draft` to `proposal`.
  - In `WorkflowEventListenerFlagOffTest.java`:
    - Add `@SpringBootTest(properties = "workflow.auto-approve=false")` so the flag-off test explicitly tests `workflow.auto-approve=false`.
  - In `ReviewController.java`:
    - Change `POST /api/specs/{vid}/approvals` to return `ResponseEntity.status(HttpStatus.GONE).body(ProblemDetail.forStatusAndDetail(HttpStatus.GONE, "Dieser Freigabe-Endpunkt wurde abgelöst. Bitte /api/features/{featureId}/workflow/approve verwenden."))`.
  - In `ApprovalController.java`:
    - Change `POST /api/specs/{specId}/gate1-approvals` to return `ResponseEntity.status(HttpStatus.GONE).body(ProblemDetail.forStatusAndDetail(HttpStatus.GONE, "Dieser Gate-1-Endpunkt wurde abgelöst. Bitte /api/features/{featureId}/workflow/approve verwenden."))`.
  - In `ReleaseService.java`:
    - Remove `release.setMergeCommitSha("abcd1234"); // Mock` in `releaseToProduction`.
  - In `DemoSimulationService.java`:
    - Allow `startDemoSimulation` when `item.getStage() == Stage.APPROVED || item.getStage() == Stage.IMPLEMENTATION`.

- [x] **Step 3: Run backend test suite and verify green**
  - Run: `./mvnw.cmd test` in `backend/`
  - Expected: All backend test classes pass with 0 failures.

---

### Task 2: Fix All Frontend TypeScript Build Errors (`npm run build` Green)

**Files:**
- Modify: `frontend/src/api/types.ts`
- Modify: `frontend/src/features/board/StagePath.tsx`
- Modify: `frontend/src/features/board/planMove.ts`
- Modify: `frontend/src/api/workflowTypes.ts`
- Modify: `frontend/src/__tests__/setup.ts`
- Modify: `frontend/src/api/client.test.ts`
- Modify: `frontend/src/api/useEventStream.test.ts`
- Modify: `frontend/src/api/workflowApi.test.ts`
- Modify: `frontend/src/api/workflowHooks.test.tsx`
- Modify: `frontend/src/features/board/BoardCard.test.tsx`

- [x] **Step 1: Reconcile `Stage` and workflow types with backend contracts**
  - In `frontend/src/api/types.ts`:
    - Replace hand-typed `export type Stage = ...` with `export type Stage = S['WorkItemView']['stage'];`.
  - In `frontend/src/features/board/StagePath.tsx` and `frontend/src/features/board/planMove.ts`:
    - Ensure `Record<Stage, ...>` or stage lookups cover all `Stage` union values from `schema.d.ts` (`DRAFT`, `APPROVAL`, `APPROVED`, `IMPLEMENTATION`, `DEV_TEST`, `STAGING`, `PRODUCTION`, `IN_DEMO`, `DEMO_DONE`, `IN_ACCEPTANCE`, `ACCEPTED`, `RELEASED`, `ARCHIVED`).
  - In `frontend/src/api/workflowTypes.ts`:
    - Update `WorkflowStatusView`, `ApprovalGateStatus`, `StageInfoView`, `CreateTemplatePayload`, and `CloneTemplatePayload` so they match the backend `WorkflowViews` / `WorkflowDtos` contracts (`currentGate`, `decisions`, `newTemplateKey`, `definition`) while keeping optional compatibility properties for existing unit test fixtures (`gateStatus`, `latestDecisions`, `newKey`, `stages`).

- [x] **Step 2: Fix test file TypeScript errors**
  - Replace `global.` with `globalThis.` in `src/__tests__/setup.ts`, `src/api/useEventStream.test.ts`, and `src/api/workflowApi.test.ts`.
  - Remove unused variables (`controller` in `setup.ts`, `rest` in `useEventStream.test.ts`, `vi` in `workflowHooks.test.tsx`).
  - Remove invalid `ok:` property from `new Response(..., { status: ... })` calls in `src/api/client.test.ts`.
  - Remove extraneous `stage: 'DRAFT'` property from `card: CardView` in `src/features/board/BoardCard.test.tsx`.

- [x] **Step 3: Verify `npm run build`, `npm run lint`, and `npm test`**
  - Run in `frontend/`: `npm run build && npm run lint && npx vitest run`
  - Expected: 0 TypeScript errors, 0 ESLint errors, all Vitest suites pass.

---

### Task 3: Frontend Approval Unification & Orphaned Workflow Components Integration

**Files:**
- Modify: `frontend/src/api/hooks.ts`
- Modify: `frontend/src/features/workflow/WorkflowStatus.tsx`
- Modify: `frontend/src/features/workflow/WorkflowTimeline.tsx`
- Modify: `frontend/src/features/workflow/TemplateSelector.tsx`
- Modify: `frontend/src/pages/workitem/ReviewTab.tsx`
- Modify: `frontend/src/pages/workitem/OverviewTab.tsx`
- Modify: `frontend/src/pages/WorkflowBoardPage.tsx`

- [x] **Step 1: Normalize `WorkflowStatus`, `WorkflowTimeline`, and `TemplateSelector` for real backend data**
  - In `WorkflowStatus.tsx`:
    - Read gate metrics from `status.currentGate ?? status.gateStatus`:
      - `isGateMet = Boolean(status.currentGate?.met ?? status.gateStatus?.gateMet)`
      - `requiredCount = status.currentGate?.requiredApprovals ?? status.gateStatus?.requiredApprovals ?? currentStageInfo?.requiredApprovals ?? 0`
      - `currentCount = status.currentGate?.approvedCount ?? status.gateStatus?.approvalCount ?? 0`
    - Read decisions from `const decisions = status.decisions ?? status.latestDecisions ?? [];` so `decisions.length` never crashes when the backend returns `decisions`.
  - In `WorkflowTimeline.tsx`:
    - Map `tom` -> `role:lead-engineer` and `paul` -> `role:product-owner` (in addition to `alex`/`DEV` and `po`/`PO`) when matching `stageDecisions` to required approver roles.
  - In `TemplateSelector.tsx`:
    - Pass `newTemplateKey: newKey.trim()` (and `newKey: newKey.trim()` for backward compatibility) in `cloneMutation.mutateAsync`.

- [x] **Step 2: Replace legacy approval card in `ReviewTab.tsx` and wire workflow components into `OverviewTab.tsx` and `WorkflowBoardPage.tsx`**
  - In `frontend/src/api/hooks.ts`:
    - Remove `useApprove` (which called the `410 Gone` endpoint `/api/specs/{vid}/approvals`).
    - Update `useSubmitSpec` `onSuccess` to also invalidate `['workflows']` so submitting a spec refreshes the workflow status on the Freigabe tab.
  - In `ReviewTab.tsx`:
    - Replace the legacy `useApprove` voting card with the workflow engine's `WorkflowStatus` component and `ApprovalModal` (`useWorkflowStatus(item.key)`, `ApprovalModal` triggered by "Freigabe entscheiden").
    - Keep the previous change-request banner (`review.data.previousChangeRequest`), the scenario review list, and inline comment threads (`useComment`, `useResolveComment`) intact!
  - In `OverviewTab.tsx`:
    - Render `WorkflowStatus` for `item.key` (with `ApprovalModal` support). If no workflow instance exists yet (404), render `TemplateSelector` + a "Workflow starten" button (`useStartWorkflow`) so `TemplateSelector` is mounted in a real route where users can assign/start a workflow template.
  - In `WorkflowBoardPage.tsx`:
    - Add a collapsible/dialog "Vorlagen verwalten" section mounting `TemplateSelector` so users can inspect and clone workflow templates directly from the Workflow Board.

- [x] **Step 3: Run frontend build, lint, and tests**
  - Run in `frontend/`: `npm run build && npm run lint && npx vitest run`
  - Expected: All builds and tests pass.

---

### Task 4: Remove Fabricated UI Content & Fix N+1 Queries

**Files:**
- Modify: `frontend/src/pages/BoardPage.tsx`
- Modify: `frontend/src/pages/AskCodePage.tsx`
- Modify: `frontend/src/pages/VersionsPage.tsx`
- Modify: `frontend/src/pages/AcceptancesPage.tsx`
- Modify: `frontend/src/pages/workitem/AcceptanceTab.tsx`
- Modify: `frontend/src/pages/workitem/ReleaseTab.tsx`

- [x] **Step 1: Remove hardcoded fake strings and fabricated objects**
  - `BoardPage.tsx`: Remove `<span className="ml-auto text-sm text-muted-foreground">Mit JIRA abgeglichen vor 2 Min.</span>`.
  - `AskCodePage.tsx`: Replace `useState('PROJ-347')` with `useState('')` and derive `const activeKey = selectedKey || allCards[0]?.key || '';`. Render an honest `EmptyState` if `allCards.length === 0` after loading, and an error banner if `useBoard` fails.
  - `VersionsPage.tsx`: Replace `useState('PROJ-347')` with `useState('')` and derive `const activeKey = selectedKey || allCards[0]?.key || '';`. Stop fabricating a client-side `Release` object with `id: specId.slice(0, 8)` when `phases.length > 0`; only show release phase details from real `/api/items/{id}/releases/demo-status` responses and label the section honestly.
  - `AcceptanceTab.tsx`: Remove the fabricated `<AcceptanceCard acceptance={{ id: 'pending-...', ... }} />` when `acceptances.length === 0`; render an honest `EmptyState` ("Noch keine Abnahme-Entscheidungen für diese Spec-Version protokolliert.") while keeping the QA / PO action buttons above it.
  - `ReleaseTab.tsx`: Remove the fabricated `Release` object (`id: specId.slice(0, 8)`) when `phases.length === 0`. Label the simulation trigger honestly as "Demo-Simulation starten" and show an honest `EmptyState` when no simulation has been started.

- [x] **Step 2: Eliminate N+1 queries on `AcceptancesPage.tsx`**
  - Refactor `AcceptancesPage.tsx` so the left column lists the candidate features (`acceptanceItems`) from the single `useBoard('ALL')` query (showing each card's key, title, and current board stage badge without calling `useSpec` + `useAcceptances` for every card in the list), and the right column (`FeatureAcceptanceDetail`) fetches `useSpec(activeKey)` + `useAcceptances(spec?.id)` only for the currently selected feature `activeKey` (plus any explicit Error/EmptyState handling).

- [x] **Step 3: Run frontend build, lint, and tests**
  - Run in `frontend/`: `npm run build && npm run lint && npx vitest run`
  - Expected: 0 errors, all tests green.

---

### Task 5: Vitest + `axe-core` Accessibility Net & Honest State Tests

**Files:**
- Modify: `frontend/package.json`
- Create: `frontend/src/__tests__/a11y.ts`
- Create: `frontend/src/__tests__/phaseBTruth.test.tsx`
- Modify: `frontend/src/features/workflow/WorkflowStatus.test.tsx`

- [x] **Step 1: Add `axe-core` helper for Vitest (`jsdom`)**
  - Install `axe-core` in `frontend` devDependencies (or use `@axe-core/playwright`'s `axe-core` dependency if already resolved; add `axe-core` explicitly in `devDependencies` for clean imports).
  - Create `frontend/src/__tests__/a11y.ts` exporting `expectNoA11yViolations(container: HTMLElement)` which runs `axe.run(container, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'] }, rules: { 'color-contrast': { enabled: false } } })` (since jsdom has no layout engine for computed contrast, while Playwright tests real contrast in Chromium) and asserts 0 serious/critical violations.

- [x] **Step 2: Write unit/integration + a11y tests for Phase B truth & workflow unification**
  - Create `frontend/src/__tests__/phaseBTruth.test.tsx` testing:
    1. `BoardPage` does not render `"Mit JIRA abgeglichen vor 2 Min."` and passes `expectNoA11yViolations`.
    2. `AcceptanceTab` renders an honest empty state (no fabricated `pending-` card) when `acceptances` is `[]`, and passes `expectNoA11yViolations`.
    3. `AcceptancesPage` only fetches spec/acceptances for the active selected item (no N+1 cascade across all cards) and passes `expectNoA11yViolations`.
    4. `AskCodePage` and `VersionsPage` do not hardcode `'PROJ-347'` when the board is empty and render an honest empty state.
    5. `ReviewTab` renders the unified `WorkflowStatus` and opens `ApprovalModal` instead of calling the legacy `/api/specs/{vid}/approvals` endpoint, and passes `expectNoA11yViolations`.
    6. `OverviewTab` renders `WorkflowStatus` when a workflow exists, or `TemplateSelector` when no workflow is started yet.

- [x] **Step 3: Run Vitest, build, and lint**
  - Run in `frontend/`: `npm run build && npm run lint && npx vitest run`
  - Expected: All test suites and `axe-core` checks pass.

---

### Task 6: Playwright E2E Suite Rewrite (`stufe1.spec.ts` & `stufe2.spec.ts`)

**Files:**
- Modify: `frontend/e2e/stufe1.spec.ts`
- Modify: `frontend/e2e/stufe2.spec.ts`
- Modify: `frontend/playwright.config.ts`

- [x] **Step 1: Rewrite `frontend/e2e/stufe1.spec.ts` for session auth & unified workflow approval**
  - Add helper `loginAs(page, username, password = 'speclab-demo')` that logs in via the `/login` page (or `/api/auth/login` + page reload) and `resetDemo(page)` that calls `POST /api/demo/reset` using the authenticated session.
  - Test the complete Stufe 1 flow:
    - Log in as `lena` (`lena` / `speclab-demo`), verify `Mein Tag` heading & run `a11y(page, 'Mein Tag')`.
    - Navigate to `Neues Feature`, select `PROJ-347`, verify Confluence hint, run `a11y(page, 'Neues Feature')`, click `Feature anlegen & Werkstatt starten`.
    - Complete Workshop step 1 (`Verstehen`) & step 2 (`Prüfen`) & step 3 (`Spec erzeugen`), run `a11y(page, 'Werkstatt')` and `a11y(page, 'Spec')`.
    - Submit Spec (`Zur Freigabe einreichen`) -> lands on `/items/PROJ-347/freigabe`, run `a11y(page, 'Freigabe')`.
    - Log in as `tom` (Lead Engineer) and approve via the unified Workflow `ApprovalModal` (`Freigabe entscheiden` -> `Freigeben` -> `Entscheidung übermitteln`).
    - Log in as `paul` (Product Owner) and approve via the unified Workflow `ApprovalModal`.
    - Verify `PROJ-347` is now in `Umsetzung` (`IMPLEMENTATION`) on the `Board` page, and run `a11y(page, 'Board')`.

- [x] **Step 2: Rewrite `frontend/e2e/stufe2.spec.ts` for real Stufe 3 routes, rejection flow, and Workflow Board**
  - Test 1: `Workflow Board & Approval Modal` — Log in as `paul`, open `/workflows/board`, run `a11y(page, 'Workflow Board')`, filter by `Meine Freigaben`, open `ApprovalModal` on `PROJ-365`, submit approval, verify modal closes and gate updates.
  - Test 2: `Workflow Rejection returns Spec to DRAFT` — Log in as `tom`, open a submitted spec on `/items/PROJ-347/freigabe` (or `PROJ-365`), open `ApprovalModal`, select `Nachbessern` (`REJECTED`) with comment `"Retry-Grenze fehlt"`, submit, and verify workflow shows `Pausiert (Nachbesserung)`.
  - Test 3: `Main Routes Honest State & Accessibility` — Navigate through `/abnahmen`, `/ask-code`, and `/versions`, verifying headings, honest state rendering, and `a11y(page, ...)` on each route.

- [x] **Step 3: Run Playwright E2E against live backend + frontend**
  - Start backend with `demo` profile and frontend dev/preview server, run `npx playwright test` in `frontend/`.
  - Expected: All Playwright E2E tests and `@axe-core/playwright` checks pass with 0 violations.
