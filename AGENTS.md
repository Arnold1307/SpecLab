# Agent instructions

Read [the engineering guide](docs/engineering-guide.md), [CLAUDE.md](CLAUDE.md), and the relevant specification before changing SpecLab.

- Follow the spec-driven workflow: update/confirm the design before implementing behavior.
- Respect backend module boundaries and frontend/backend contract definitions.
- Keep implementation status, tests, API docs, and roadmap consistent.
- Use existing agents and skills in `.claude/agents/` and `.claude/skills/`; do not create duplicates without a clear gap.
- Keep credentials local; run relevant verification from CLAUDE.md/README and `git diff --check`.

Use the [documentation maintenance skill](.agents/skills/documentation-maintenance/SKILL.md) and [read-only reviewer](.agents/agents/documentation-reviewer.md) for docs changes.

