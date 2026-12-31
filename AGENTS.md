# Agent instructions

- Only change interfaces with `@Rule`, `@ThrowsWhen`, `@Requires`, `@Ensures`, `@Modifies` or `@Invariant` (`*Contract.java`), the files in `backend/src/test/contracts`, and the acceptance tests (`@ContractTest`, `@ContractApproval`, `@ComparisonTest`, `@TestValues`, `@TestValueSource`) when the task explicitly asks for it.
- Never set `rulewright.approve`, use `checkStrength = false`, add to `allowed`, narrow test values, or lower `tries` to turn a test green.
- When a contract test fails, first follow the counterexample and fix the implementation.
- If a rule cannot be satisfied or contradicts another, stop and tell the human its id, the counterexample, and the reason.
- Keep Spring Modulith boundaries clean (`ModularityTest`).
- Before finishing, run the relevant Maven tests (including contract tests and `ModularityTest`), name the reports in `backend/target/contracts`, and run `git diff --check`.
