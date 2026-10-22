---
name: design-spec
description: Shape a SpecLab feature request into a reviewable design spec and implementation plan with testable behavior and clear module ownership.
---

# Design a SpecLab change

1. Read `CLAUDE.md`, the relevant user and architecture documentation, and related specs/plans to understand existing behavior and vocabulary.
2. State the user problem and intended outcome. Identify affected roles, workflow stages, and the current behavior that will change.
3. Define acceptance criteria as observable behavior. Include normal, boundary, empty, unauthorized, and failure paths where relevant.
4. Specify UI states, API requests/responses and error semantics, persistence/audit changes, access rules, and integration behavior.
5. Identify owning Spring Modulith modules and frontend features. Describe cross-module interaction through public root APIs or events.
6. Record assumptions and open questions separately. Avoid inventing requirements; choose a narrow default only when it is safe to proceed.
7. Save the design under `docs/superpowers/specs/` and a sequenced implementation plan under `docs/superpowers/plans/`, matching nearby naming and structure.
8. Include regression scenarios and exact relevant verification commands in the plan. Review the design against existing project constraints before presenting it.

Do not begin implementation unless the user requested implementation as part of the same task.
