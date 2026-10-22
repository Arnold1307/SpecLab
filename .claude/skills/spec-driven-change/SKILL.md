---
name: spec-driven-change
description: Plan and implement SpecLab changes from a design spec or explicit product requirement, preserving traceability and project conventions.
---

# Spec-driven change

Use this for feature work, behavior changes, or implementation plans.

1. Read `CLAUDE.md`, the relevant design spec in `docs/superpowers/specs/`, and any matching plan in `docs/superpowers/plans/`.
2. Identify acceptance criteria, API and UI behavior, security rules, module owners, persistence impact, and explicit non-goals. If a requirement is ambiguous, make the safest narrow interpretation and record it.
3. Trace each criterion to the relevant backend/frontend code and regression coverage before editing.
4. Implement in the owning module or feature. Keep changes cohesive and preserve existing conventions.
5. Check the implementation against every criterion, including failure, authorization, empty, and boundary cases.
6. Report the files changed, criterion coverage, verification performed, and any unresolved gap. Do not claim checks that were not run.

Keep plans and specs under the existing `docs/superpowers/` structure. Do not silently rewrite approved requirements to fit an implementation.
