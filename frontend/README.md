# SpecLab Frontend

React 19 + TypeScript + Vite + Tailwind CSS 4 (shadcn/Base UI components), data fetching with React Query.

## Development

```bash
npm install
npm run dev        # http://localhost:5173, proxies /api to http://localhost:8080
```

The backend must be running (see the root `README.md`). In profile `demo` you can log in as `lena`, `tom`, `sara`
or `paul` with the password `speclab-demo`.

## Scripts

| Command | Purpose |
|---|---|
| `npm run dev` | Vite dev server with HMR |
| `npm run build` | Type check (`tsc -b`) and production build to `dist/` |
| `npm run lint` | Oxlint (`.oxlintrc.json`) |
| `npm run test` | Vitest unit/integration tests incl. axe-core a11y checks |
| `npm run e2e` | Playwright against a running stack in demo mode (default `http://localhost:8081`, override with `SPECLAB_URL`) |
| `npm run api:gen` | Regenerate `src/api/schema.d.ts` from the backend's OpenAPI schema (backend must run on :8080) |

## Structure

- `src/app` — app shell, router, `PersonaProvider` (auth state from `GET /api/auth/me`)
- `src/api` — `apiFetch` client (session cookie + `X-XSRF-TOKEN` header), generated schema, React Query hooks
- `src/pages` — pages (`LoginPage`, `BoardPage`, `WorkflowBoardPage`, `MyDayPage`, `AdminUsersPage`, …)
- `src/features` — feature components (`workflow`, `spec`, `review`, `workshop`, `acceptance`, `release`, `admin`, …)
- `src/components/ui`, `src/shared` — shared UI building blocks
- `e2e/` — Playwright suites (`stufe1.spec.ts`, `stufe2.spec.ts`)

## Production

`Dockerfile` builds the app and serves it with Nginx (`nginx.conf`), which also proxies `/api/` to the backend and
blocks `/actuator/`. See `docs/08-operations.md`.
