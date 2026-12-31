---
name: change-verification
description: Select and run the right SpecLab checks for a code change and report evidence without overstating verification.
---

# Change verification

1. Inspect the diff and identify affected backend modules, frontend areas, API contracts, migrations, and security behavior.
2. Choose checks proportionate to the change. Backend commands are documented in `CLAUDE.md` (`./backend/mvnw test`, targeted `-Dtest=...`, and `./backend/mvnw verify`). Frontend checks are `cd frontend && npm run lint`, `npm run test`, `npm run build`, and `npm run e2e`.
3. For backend module changes, include `ModularityTest` or the full `verify` suite when feasible. For API changes, check contract generation/types and affected client behavior. For UI changes, check lint, tests, and production build.
4. Inspect command exit codes and relevant output. Do not infer success from a started process or partial log.
5. Report exact commands and outcomes. Distinguish passed, failed, skipped, and not run. Include environment blockers such as unavailable Docker/Testcontainers.

Do not run destructive database reset commands unless the user explicitly requested a reset.
