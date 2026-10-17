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
- ✅ Demo data generation and reset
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
- ✅ Demo reset only in profile `demo` and only for admins

**B) Frontend Truth ✅**
- ✅ No fabricated content (fake sync times, placeholder cards, mock release data)
- ✅ One approval path via the workflow engine; legacy approval endpoints answer `410`
- ✅ TypeScript build green, honest error states, N+1 fetching removed
- ✅ Vitest + axe-core tests, Playwright suite rewritten for session login

**C) Operations ✅**
- ✅ Demo seeds separated (`db/demo`, profile `demo` only), `flyway.clean` disabled outside demo
- ✅ Authoritative `AiStatus`, fail fast without `ANTHROPIC_API_KEY` in production
- ✅ Actuator liveness/readiness probes, other actuator endpoints admin-only
- ✅ Multi-stage, non-root Dockerfiles; Compose with named volume, healthchecks, internal backend
- ✅ GitHub Actions CI (backend, frontend, Docker), operations runbook (`08-operations.md`)

**D) Real Jira Integration — open**
- [ ] Outbound status sync and inbound status polling against a live Jira Cloud sandbox
- [ ] Adapter selectable by profile without code changes (demo adapters stay for profile `demo`)
- [ ] Signed/authenticated inbound sync

**Follow-ups**
- [ ] Playwright E2E suite in CI (needs a running stack)
- [ ] DB credentials via environment instead of fixed values in `docker-compose.yml`
- [ ] k6 load test in CI

---

### Phase 4: Enterprise Features (Stufe 4+)

#### Authentication & Authorization
- [x] Session-based authentication with accounts (Stufe 3 A)
- [ ] OAuth2/OpenID Connect integration (SSO)
- [ ] Role-based access control (RBAC) beyond admin / persona roles
  - Organization admin
  - Team lead
  - Contributor
  - Viewer
- [ ] API key management for integrations
- [ ] Audit logging of user actions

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
  - Live bi-directional sync with external Jira Cloud/Server
  - Custom field mapping
- [ ] GitHub/GitLab integration
  - Auto-create branches
  - Generate pull requests
  - Spec-as-code
- [ ] Confluence/Wiki integration
  - Publish specs to wiki
  - Link to design docs
  - Keep in sync
- [ ] Webhook support
  - Event-driven integrations
  - CI/CD pipeline triggers
  - Third-party notifications

#### Advanced AI Features
- [ ] Custom prompt templates
  - Organization-specific templates
  - Domain-specific language
- [ ] Multi-model support
  - Claude Sonnet (latest)
  - Alternative models (Gemini, GPT-4)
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
- Persona taken from the session only; admin role for account management and demo reset
- API key and bootstrap admin via environment variables
- Parameterized JPA queries

Target:
- OAuth2/OIDC integration
- DB credentials and other secrets via a secrets store
- API key rotation
- Encrypted secrets management
- Rate limiting
- CORS configuration
- WAF integration
```

---

Last Updated: 2026-10-17
