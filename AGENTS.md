# Agent instructions

Read [the engineering guide](docs/engineering-guide.md), [CLAUDE.md](CLAUDE.md), and the relevant specification before changing SpecLab.

- Follow the spec-driven workflow: update/confirm the design before implementing behavior.
- Respect backend module boundaries and frontend/backend contract definitions.
- Keep implementation status, tests, API docs, and roadmap consistent.
- Use existing agents and skills in `.claude/agents/` and `.claude/skills/`; do not create duplicates without a clear gap.
- Keep credentials local; run relevant verification from CLAUDE.md/README and `git diff --check`.

Use the [documentation maintenance skill](.agents/skills/documentation-maintenance/SKILL.md) and [read-only reviewer](.agents/agents/documentation-reviewer.md) for docs changes.

## Rulewright contracts

- Only change interfaces with `@Rule`, `@ThrowsWhen`, `@Requires`, `@Ensures`, `@Modifies` or `@Invariant` (`*Contract.java`), the files in `backend/src/test/contracts`, and the acceptance tests (`@ContractTest`, `@ContractApproval`, `@ComparisonTest`, `@TestValues`, `@TestValueSource`) when the task explicitly asks for it.
- Never set `rulewright.approve`, use `checkStrength = false`, add to `allowed`, narrow test values, or lower `tries` to turn a test green.
- When a contract test fails, first follow the counterexample and fix the implementation.
- If a rule cannot be satisfied or contradicts another, stop and tell the human its id, the counterexample, and the reason.
- Keep Spring Modulith boundaries clean (`ModularityTest`).
- Before finishing, run the relevant Maven tests (including contract tests and `ModularityTest`), name the reports in `backend/target/contracts`, and run `git diff --check`.
