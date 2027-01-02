# Roadmap & Next Steps

## Vision

SpecLab aims to become the central platform for AI-assisted specification management, enabling teams to create higher-quality specs faster while maintaining full traceability and collaboration.

## Development Phases

### Phase 1: Core Functionality ✅ (Stufe 1)

**Completed**:
- ✅ Work item management (features, incidents)
- ✅ Specification authoring with versions
- ✅ Workshop sessions for specification discovery
- ✅ Basic review workflows
- ✅ Frontend UI for core workflows
- ✅ AI integration with Anthropic Claude
- ✅ PostgreSQL persistence with Flyway migrations

**Key Achievement**: Full-stack application with end-to-end specification workflows.

---

### Phase 2: Advanced Workflows ✅ (Stufe 2)

**Completed**:
- ✅ Multi-stage approval gates (Gate-1, Gate-2, Gate-3)
- ✅ Configurable template-based Workflow Engine (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`, plus custom/cloned templates)
- ✅ Role-based approval decisions (`APPROVED`, `REJECTED`, `ABSTAIN`) with automatic stage transitions and rejection pause/resubmit flow
- ✅ Stage timeout monitoring (`WorkflowTimeoutJob`) with 75% reminders and 100% escalations
- ✅ Bidirectional Jira status synchronization (`WorkflowJiraSyncService`)
- ✅ Workflow Board UI (`/workflows/board`, `/freigaben`) with filters (`ALL`, `AWAITING_ME`, `BLOCKED`), `WorkflowTimeline`, `WorkflowStatus`, `ApprovalModal`, and `TemplateSelector`
- ✅ Acceptance testing workflows
- ✅ Release management and 3-phase demo simulation
- ✅ Changelog tracking & immutable workflow audit trail (`workflow_events`)

**Key Achievement**: Production-ready template-driven approval workflows, timeout escalations, and release management.

---

### Phase 3: De-Prototyping (Stufe 3) 🚧

Goal: turn the prototype into credible software — demoable without apology, foundations that hold real users.
Design: `docs/superpowers/specs/2026-10-16-speclab-stufe3-de-prototyping-design.md`, plans in `docs/superpowers/plans/`.

**A) Identity & Security ✅**
- ✅ Accounts (`app_users`) with BCrypt passwords, session login (Spring Security + Spring Session JDBC), CSRF
- ✅ Persona derived from the session — `X-Persona` header and `personaId` overrides removed (approval spoofing closed)
- ✅ Admin role and account management (`/api/admin/users`), bootstrap admin via environment

**B) Frontend Truth ✅**
- ✅ No fabricated content (fake sync times, placeholder cards, mock release data)
- ✅ One approval path via the workflow engine; legacy approval endpoints answer `410`
- ✅ TypeScript build green, honest error states, N+1 fetching removed
- ✅ Vitest + axe-core tests, Playwright suite rewritten for session login

**C) Operations ✅**
- ✅ Seed data removed from the application, `flyway.clean` disabled
- ✅ Authoritative `AiStatus`, fail fast without `ANTHROPIC_API_KEY` in production
- ✅ Actuator liveness/readiness probes, other actuator endpoints admin-only
- ✅ Multi-stage, non-root Dockerfiles; Compose with named volume, healthchecks, internal backend
- ✅ GitHub Actions CI (backend, frontend, Docker), operations runbook (`08-operations.md`)

**D) Real Jira Integration — code done, live check open**
- [x] Outbound status sync via `JiraTicketSystem`/`JiraClient` (Jira REST v3, Basic auth, link-only writes)
- [x] Adapter selectable by profile without code changes (`SPECLAB_JIRA_ENABLED`, local adapters stay as fallback)
- [x] Authenticated inbound sync via `JiraPoller` + `WorkflowJiraSyncService.syncFromJira`, divergence recorded as workflow event
- [ ] Live check against a real Jira Cloud sandbox (needs credentials from the operator; never run so far)

**Follow-ups**
- [x] Playwright E2E suite in CI — the `e2e` job builds the frontend, serves it via `vite preview` on 8081 and runs the API-mocked suite (7 tests incl. axe); no backend needed
- [x] DB credentials via environment instead of fixed values in `docker-compose.yml` — `SPECLAB_DB_USER`/`SPECLAB_DB_PASSWORD` are required (compose fails fast), template in `.env.example`; backend `application.yml` reads the same variables
- [x] k6 load test in CI — manual workflow `load-test.yml` (`workflow_dispatch`, PostgreSQL service, backend, `grafana/k6`); verified locally: 25 VUs, 4 min, 0 % failed, p95 ≈ 9 ms

---

### KI-SDLC Wellen 1–6 ✅ (2026-10-18 … 2026-10-22)

Blueprint: `docs/superpowers/specs/2026-10-18-speclab-ki-sdlc-workflow-design.md` (section 8). Each wave got its own design and plan in `docs/superpowers/`.

- ✅ **Welle 1 — Modellfreiheit & Governance:** model catalog (`ModelCatalog`, `ModelChoices`), selection per AI purpose, admin restriction, `modelRef` in `llm_call` audit; plus SSO-style project roles (PO/BA/RE/DEV/QA/VIEWER, org admin) and audit trail with retention (V10–V12)
- ✅ **Welle 2 — Projekt-Repo & Rückfluss:** GitLab merge detection, released specs flow back as `SPEC` knowledge (`ReleasedSpecBackflow`), version view for PO/BA; settings menu with encrypted AI connection settings
- ✅ **Welle 3 — Wissensbasis 2.0 & `/ask`:** knowledge kinds, proposals with origin/status lifecycle (propose → accept/reject), `/ask` with cited sources (V14, V18)
- ✅ **Welle 4 — Grill & Spec mit Quellen:** recommended answers in the workshop grill (`challenge.md`, purpose `GRILL`), sources and assumptions in generated specs
- ✅ **Welle 5 — Ticket-Ableitung & Übergabe:** ticket plan from requirements (blocking dependencies, confirm-before-create), read-only repo access, Markdown handoff package, spec questions (`purpose=TICKETS`, V20)
- ✅ **Welle 6 — Spec-Retro:** retro reads the work item trail, max. 5 grounded findings, proposals into the knowledge base (module `retro`, V21); verified 2026-10-22: backend 639 tests BUILD SUCCESS, frontend lint/182 tests/build green, e2e 7/7, CI success

**Bewusst außerhalb (blueprint section 10):** repository write operations, coding agents and code review are not SpecLab waves — SpecLab steuert nur Spezifikationsarbeit.

---

### Phase 4: Enterprise Features (Stufe 4+)

#### Authentication & Authorization
- [x] Session-based authentication with accounts (Stufe 3 A)
- [ ] OAuth2/OpenID Connect integration (SSO) — implemented as optional login with accounts bound to `iss`/`sub` (V39); open: verification against the company IdP
- [x] Role-based access control (RBAC) beyond admin / persona roles — project roles PO/BA/RE/DEV/QA/VIEWER plus org admin (KI-SDLC Welle 1, identity + project modules)
- [x] API key management for integrations (`api_tokens` V10, `ApiTokenPrincipal`, token UI)
- [x] Audit logging of user actions (hash-chained `audit_log` V11, verify/export UI, retention Welle 1)

#### Advanced Analytics
- [ ] Specification quality metrics
  - Requirements completeness
  - Test coverage
  - Decision traceability
- [ ] Workflow analytics
  - Time to approval
  - Review cycle times
  - Bottleneck identification
- [ ] AI usage analytics
  - Cost tracking
  - Token consumption
  - Most used prompts
- [ ] Dashboard with insights
  - Team productivity
  - Spec trends
  - Quality trends

#### Integration Ecosystem
- [ ] Real Jira REST/Webhook integration
  - [x] Bi-directional sync implemented (`JiraTicketSystem` outbound, `JiraPoller` inbound) — live check against a real sandbox still open (Phase 3 D)
  - Custom field mapping
- [x] GitLab merge detection feeding the knowledge base (KI-SDLC Welle 2)
- [ ] GitHub/GitLab integration beyond merge detection
  - Auto-create branches / generate pull requests / spec-as-code — **out of scope per KI-SDLC blueprint** (SpecLab stays read-only on code)
- [ ] Confluence/Wiki integration
  - Publish specs to wiki
  - Link to design docs
  - Keep in sync
- [x] Webhook support — signierte ausgehende Webhooks (Modul `webhook`, V33): Abos per Admin-API `/api/admin/webhooks`, Zustellung mit Wiederholung und Backoff, Zustellprotokoll pro Abo. Ziele nur https und ohne interne Adressen. Admin-Oberfläche unter `/admin/webhooks` (E2E-Test `webhooks.spec.ts`). Offen: Secret-Rotation, Wiederholung einzelner Zustellungen.
  - Event-driven integrations
  - CI/CD pipeline triggers
  - Third-party notifications

#### Advanced AI Features
- [ ] Custom prompt templates
  - Organization-specific templates
  - Domain-specific language
- [ ] Multi-model support
  - [x] Per-purpose model choice from an admin-restricted catalog, `modelRef` audited (KI-SDLC Welle 1) — Anthropic-only by design
  - Alternative models (Gemini, GPT-4) — contrary to blueprint decision "provider other than anthropic aborts startup"
  - Model comparison
- [ ] Prompt optimization
  - A/B testing
  - Quality metrics
  - Cost optimization
- [ ] Specialized AI agents
  - Security requirements specialist
  - Performance architect
  - QA strategist
  - Documentation specialist

#### Enhanced Collaboration
- [ ] Real-time collaborative editing
  - Multiple users editing simultaneously
  - Conflict resolution
  - Change suggestions
- [ ] Comments & discussion threads
  - Nested replies
  - Mention notifications
  - Resolution tracking
- [ ] Version comparison
  - Diff view
  - What changed and why
  - Blame/history tracking
- [ ] Notifications
  - Persistent in-app notification inbox
  - SMTP email delivery channel
  - Slack/Teams webhook channel

#### Advanced Search & Discovery
- [ ] Full-text search across all specs
- [ ] Advanced filters
  - By technology stack
  - By team
  - By complexity level
- [ ] Similar spec discovery
  - Reuse existing patterns
  - Avoid duplication
- [ ] Spec templates library
  - Common patterns
  - Best practices
  - Organization standards

#### Quality Assurance
- [ ] Automated spec validation
  - Completeness checks
  - Consistency validation
  - Best practice linting
- [ ] Spec quality scoring
  - Readability metrics
  - Coverage metrics
  - Risk assessment
- [ ] Test case generation
  - AI-generated test scenarios
  - Coverage analysis
  - Test prioritization
- [ ] Traceability matrix
  - Requirements to tests
  - Tests to code
  - Code to requirements

#### DevOps & Deployment
- [ ] Kubernetes-ready deployment
  - Helm charts
  - Multi-region support
- [ ] Database scaling
  - Connection pooling optimization
  - Read replicas
  - Partitioning strategies
- [ ] Performance optimization
  - Caching strategies
  - CDN for static assets
  - Query optimization
- [ ] High availability
  - Load balancing
  - Failover strategies
  - Backup and recovery

#### Extensibility
- [ ] Plugin system
  - Custom processors
  - Custom AI behaviors
  - Custom UI components
- [ ] API SDKs
  - Python SDK
  - JavaScript SDK
  - Java SDK
- [ ] Webhooks
  - Spec creation/update events
  - Approval events
  - Integration events

---

## Architectural Improvements

### Performance

```
Current State:
- Single-server backend
- No caching layer
- Strategic database indexes on core & workflow tables

Target State:
- Redis caching for frequently accessed data
- Query optimization with proper indexes
- Connection pooling optimization
- Frontend pagination and lazy loading
- API response compression
```

### Scalability

```
Current:
- Modular monolithic backend (Spring Modulith)
- Single database
- Virtual threads + scheduled jobs

Target:
- Message queue for async tasks (Kafka/RabbitMQ)
- Database read replicas
- Microservice extraction (if needed)
- Horizontal scaling capability
```

### Reliability

```
Current:
- Structured error handling (ProblemDetail)
- Transactional event publication (Spring Modulith)
- Actuator liveness/readiness probes, Compose healthchecks and restart policies
- Persistent DB volume, documented backup/restore

Target:
- Resilience4j for fault tolerance
- Retry logic with exponential backoff (AI gateway already retries)
- Circuit breaker for external services
- Graceful degradation
- Metrics dashboards / alerting on top of Actuator
```

### Security

```
Current:
- Session login (Spring Security + Spring Session JDBC), CSRF protection, BCrypt passwords
- Persona taken from the session only; admin role for account management
- API key and bootstrap admin via environment variables
- Parameterized JPA queries
- Optional OIDC login (oauth2Login), active when a client registration is configured (see docs/08-operations.md)

Target:
- OIDC login in production operation (verify configuration against the company IdP)
- DB credentials and other secrets via a secrets store
- API key rotation
- Encrypted secrets management
- Rate limiting
- CORS configuration
- WAF integration
```

---

## Modernisierung und Befunde (2026-10-25)

- ✅ Spec-Qualität: Abhängigkeits- und Annahmenprüfung (`DEPENDENCIES`, `ASSUMPTIONS`).
- ✅ Einreichung mit offenen Befunden verlangt eine Begründung, Audit-Aktion `SPEC_SUBMITTED_WITH_FINDINGS`.
- ✅ Versionsvergleich, erste Stufe (strukturiert, Panel im Spec-Tab). Offen: zeichenweiser Textdiff, Verlinkung von Änderungsgründen.
- ✅ Einheitliche Fehler- und Wiederholen-Darstellung auf den Seiten mit Ladefehlern.
- ✅ Volltextsuche über freigegebene Specs und angenommenes Projektwissen (Stufe 1, `GET /api/projects/{id}/search`, Seite `/suche`). Offen: Wiki- und Repo-Inhalte, Filter.
- ✅ Befehlspalette mit Strg/Cmd+K: Seiten öffnen per Tastatur, Admin-Seiten nur für Admins.
- ⏳ Offen: Schwellenwerte der Qualitätsregeln mit Product Ownern, Barrierefreiheitsprüfung (Fokus, Screenreader), Benachrichtigungen, Kennzahlen.

Ist-Check mit Befunden nach Priorität und Feature-Ideen: [`09-verbesserungen-und-befunde.md`](./09-verbesserungen-und-befunde.md). Aktueller Umsetzungsplan für Version 0.1.1: [`superpowers/plans/2026-10-25-speclab-qualitaet-und-wartung.md`](superpowers/plans/2026-10-25-speclab-qualitaet-und-wartung.md).

Erledigt: verteilte Login-Sperre, Auto-Approve standardmäßig aus, Fehler-/Retry-Zustand beim Projektladen und erste deterministische Spec-Vollständigkeitsprüfung. Nächste Produktwelle: Abhängigkeiten von Anforderungen bewerten, Versions-Diff für Specs, projektberechtigte Volltextsuche, konsistente Lade-/Fehlerzustände und Barrierefreiheit. Major-Updates (TypeScript 7, Anthropic SDK 3, Flyway 13 mit Boot-Update, Java 25/PostgreSQL 18) bleiben separate Kompatibilitätsarbeiten.

Last Updated: 2026-10-25
