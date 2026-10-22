---
name: react-feature
description: Build or update a SpecLab user-facing feature with the existing React, TypeScript, React Query, API, and accessibility patterns.
---

# React feature work

1. Inspect the owning page and nearby feature components, API hooks, types, and tests before editing.
2. Keep feature-specific UI in `frontend/src/features/<feature>/`; compose it from the appropriate page under `frontend/src/pages/`.
3. Use the shared API client and established React Query hooks. Invalidate or update the relevant query after mutations so the UI reflects server state.
4. Handle loading, empty, error, and success states consistently. Respect backend input limits for immediate feedback, without treating client checks as security controls.
5. Keep UI text German, preserve correct umlauts, and use semantic controls with labels, keyboard support, and visible focus.
6. Add focused Vitest coverage for user-visible state and interactions. Update API-mocked Playwright coverage for important end-to-end flows.
7. Run `npm run lint`, the relevant tests (or `npm run test`), and `npm run build` when practical. Report what actually ran.
