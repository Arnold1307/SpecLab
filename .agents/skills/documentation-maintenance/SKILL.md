---
name: speclab-documentation-maintenance
description: Use when updating SpecLab specifications, architecture/API docs, implementation status, development guides, or roadmap.
---

# SpecLab documentation maintenance

Read [the engineering guide](../../../docs/engineering-guide.md), [CLAUDE.md](../../../CLAUDE.md), and the related spec and implementation.

## Workflow

1. Identify whether the change is a specification, implemented behavior, or future roadmap item; label it accurately.
2. For behavior changes, align the specification, backend/frontend contracts, tests, API/data docs, and roadmap.
3. Preserve module boundaries and terminology; link to existing `.claude` skills instead of duplicating their procedures.
4. Check local-demo credentials and feature claims against current seed/configuration; do not promote demo-only behavior as a general default.
5. Verify with the narrowest relevant commands in CLAUDE.md/README, check links, and run `git diff --check`.

