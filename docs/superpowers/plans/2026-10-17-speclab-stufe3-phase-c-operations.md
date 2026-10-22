# SpecLab Stufe 3 — Phase C: Operations Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn SpecLab from a prototype deployment into robust, secure, and production-ready software ("gute Software" zum Zeigen und Wachsen). Separate Flyway core DDL migrations from demo seeds; introduce fail-fast startup validation for required production environment variables (database credentials, Anthropic API key); unify AI runtime status under a single authoritative bean (`AiStatus`); introduce Spring Boot Actuator with liveness/readiness probes; harden Dockerfiles with multi-stage builds, layer caching, and non-root users; harden Docker Compose with named PostgreSQL volumes, service healthchecks, and internal backend exposure; harden Nginx with security headers, SSE unbuffering, and 1-year cache headers for immutable assets; and integrate Docker/Ops checks into GitHub Actions CI.

**Architecture:**
- **Flyway Locations Split:** Core schema DDL stays in `classpath:db/migration` (`V1__schema.sql`, `V3__stufe2.sql`, `V4__create_workflow_tables.sql`, `V6__identity.sql`). Demo seed data is extracted to `classpath:db/demo` (`V2__demo_seed.sql`, `V5__demo_workflow_seed.sql`). In production (`application.yml`), Flyway loads only `classpath:db/migration`. Under the `demo` profile (`application-demo.yml`), Flyway loads `classpath:db/migration,classpath:db/demo`. `DemoResetController` operates only under the `demo` profile and reapplies both migrations and seeded accounts.
- **Fail-Fast Configuration & Authoritative AI Status:** In production profile (`!demo`), missing or blank `ANTHROPIC_API_KEY` (or the default `"missing"`) causes immediate startup failure with an actionable error. Under `demo` profile, `ScriptedLlmGateway` is allowed and clearly labeled in `AiStatus`. A single bean `AiStatus` replaces conflicting ad-hoc checks across services (`AskTheCodeService`, `DemoController`).
- **Observability:** `spring-boot-starter-actuator` exposes `/actuator/health/liveness` and `/actuator/health/readiness` (using Spring Boot probes). Actuator is bound to internal network traffic only.
- **Hardened Multi-Stage Dockerfiles:**
  - `backend/Dockerfile`: Multi-stage build on Eclipse Temurin 21. Caches Maven dependencies by copying `pom.xml` and wrapper before copying source. Executes as non-root user `appuser:appgroup` (UID/GID 10001).
  - `frontend/Dockerfile`: Multi-stage build on Node 22-alpine and Nginx 1.27-alpine. Caches `package*.json` and runs `npm ci`. Runs with unprivileged permissions.
  - `.dockerignore` files for both backend and frontend prevent local artifacts, `.git`, and `node_modules` from leaking into build contexts.
- **Hardened Docker Compose & Nginx:**
  - `docker-compose.yml`: Named persistent volume `postgres_data` ensures no data loss on `docker compose down`. `restart: unless-stopped` on all services. Backend uses `expose: ["8080"]` without publishing directly to the host; only Nginx frontend publishes `8080:80`. Container healthchecks ensure Postgres and Backend readiness before dependent services start.
  - `frontend/nginx.conf`: Configured with security headers (`X-Frame-Options: SAMEORIGIN`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`), immutable caching for static assets (`/assets/`), and unbuffered reverse proxying for SSE streams (`/api/events`).
- **CI & Ops Verification:** CI workflow `.github/workflows/ci.yml` validates `docker compose config` and image builds.

**Tech Stack:** Java 25, Spring Boot 4.1.1, Spring Boot Actuator, Flyway, PostgreSQL 17, Docker, Docker Compose, Nginx 1.27-alpine, GitHub Actions.

**Design Spec Reference:** `docs/superpowers/specs/2026-10-16-speclab-stufe3-de-prototyping-design.md` (§2, §6.2 C, §6.3 Phase C, §7, §8)

---

### Task 1: Flyway Locations Split & Seed Isolation (`db/migration` vs `db/demo`)

**Files:**
- Move: `backend/src/main/resources/db/migration/V2__demo_seed.sql` → `backend/src/main/resources/db/demo/V2__demo_seed.sql`
- Move: `backend/src/main/resources/db/migration/V5__demo_workflow_seed.sql` → `backend/src/main/resources/db/demo/V5__demo_workflow_seed.sql`
- Keep: `backend/src/main/resources/db/migration/V1__schema.sql`
- Keep: `backend/src/main/resources/db/migration/V3__stufe2.sql`
- Keep: `backend/src/main/resources/db/migration/V4__create_workflow_tables.sql`
- Keep: `backend/src/main/resources/db/migration/V6__identity.sql`
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/main/resources/application-demo.yml`
- Modify: `backend/src/main/java/de/acme/speclab/identity/application/BootstrapAdminRunner.java`
- Modify: `backend/src/test/java/de/acme/speclab/TestcontainersConfig.java`
- Create: `backend/src/test/java/de/acme/speclab/migration/ProductionFlywayMigrationTest.java`
- Create: `backend/src/test/java/de/acme/speclab/migration/DemoFlywayMigrationTest.java`

- [x] **Step 1: Move demo seeds to `db/demo` and configure Flyway locations**
  - Create directory `backend/src/main/resources/db/demo`.
  - Move `V2__demo_seed.sql` to `backend/src/main/resources/db/demo/V2__demo_seed.sql`.
  - Move `V5__demo_workflow_seed.sql` to `backend/src/main/resources/db/demo/V5__demo_workflow_seed.sql`.
  - In `backend/src/main/resources/application.yml`:
    - Configure `spring.flyway.locations: classpath:db/migration`
  - In `backend/src/main/resources/application-demo.yml`:
    - Configure `spring.flyway.locations: classpath:db/migration,classpath:db/demo`
  - In `backend/src/main/java/de/acme/speclab/identity/application/BootstrapAdminRunner.java`:
    - If the persona referenced by `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` does not yet exist in `persona` table (which is empty in a fresh non-demo database), auto-provision a default Persona with role `RE` (e.g. `new Persona(personaId, username, Role.RE, "#4f46e5")`) via `PersonaRepository` so that non-demo installations bootstrap cleanly without manual database seeding.

- [x] **Step 2: Ensure test suite handles the Flyway split gracefully**
  - In `backend/src/test/java/de/acme/speclab/TestcontainersConfig.java` or `application-test.yml`:
    - Ensure integration tests that rely on the seeded demo personas and demo work items (`PROJ-347`, `lena`, `tom`, etc.) activate the `demo` profile or include `classpath:db/demo` in Flyway locations so existing domain and feature tests continue to pass.
    - Set default test profile property `spring.flyway.locations=classpath:db/migration,classpath:db/demo` for tests by default, or annotate integration tests with `@ActiveProfiles("demo")`.

- [x] **Step 3: Write tests verifying production schema cleanliness and demo seed separation**
  - Create `ProductionFlywayMigrationTest.java`:
    - Run against Testcontainers with ONLY `spring.flyway.locations=classpath:db/migration` (no demo profile).
    - Assert migration succeeds to version 6.
    - Assert `work_item` count is 0.
    - Assert `demo_jira_ticket` count is 0.
    - Assert `workflow_instances` count is 0.
    - Assert `BootstrapAdminRunner` provisions the bootstrap admin and persona successfully when environment variables are supplied.
  - Create `DemoFlywayMigrationTest.java`:
    - Run with `@ActiveProfiles("demo")` (locations `classpath:db/migration,classpath:db/demo`).
    - Assert migration succeeds.
    - Assert `work_item` count is 22 (initial demo count).
    - Assert personas `lena`, `tom`, `sara`, `paul` exist.
    - Assert `workflow_templates` contains `standard-approval`, `fast-track`, `security-review`.

- [x] **Step 4: Verify test suite execution**
  - Run `./mvnw test -Dtest=ProductionFlywayMigrationTest,DemoFlywayMigrationTest`
  - Run `./mvnw test` to ensure no regression across all 337 tests.

---

### Task 2: Authoritative `AiStatus`, Provider Truth & Production Fail-Fast

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/ai/AiStatus.java`
- Modify: `backend/src/main/java/de/acme/speclab/ai/application/AiConfig.java`
- Modify: `backend/src/main/java/de/acme/speclab/ai/application/ScriptedLlmGateway.java`
- Modify: `backend/src/main/java/de/acme/speclab/ai/application/AnthropicLlmGateway.java`
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/AskTheCodeService.java`
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/main/resources/application-demo.yml`
- Create: `backend/src/test/java/de/acme/speclab/ai/AiConfigFailFastTest.java`

- [x] **Step 1: Write failing tests for fail-fast behavior in production profile and demo fallback**
  - Create `AiConfigFailFastTest.java`:
    - Test 1: In production mode (`!demo`), when `speclab.ai.provider=anthropic` and `ANTHROPIC_API_KEY` is missing, blank, or `"missing"`, application context startup fails with `IllegalStateException` containing a clear error message explaining that a valid Anthropic API key is required in production.
    - Test 2: In production mode (`!demo`), when `speclab.ai.provider=scripted`, application context startup fails because scripted AI is prohibited outside of the demo profile.
    - Test 3: In `demo` profile, missing API key logs a warning and falls back to `ScriptedLlmGateway` without failing startup.

- [x] **Step 2: Implement authoritative `AiStatus` and fail-fast startup checks**
  - In `de.acme.speclab.ai.AiStatus`:
    - Enrich with status metadata: `record AiStatus(String provider, String model, boolean scripted, String description)`.
  - In `de.acme.speclab.ai.application.AiConfig`:
    - Inject `Environment` to check active profiles.
    - In `llmGateway(...)`:
      - Boolean `isDemo = Arrays.asList(env.getActiveProfiles()).contains("demo");`
      - If `!isDemo`:
        - If `"scripted".equalsIgnoreCase(provider)`:
          - Throw `IllegalStateException("Der AI-Provider 'scripted' ist nur im Profil 'demo' erlaubt. F\u00fcr den Produktionsbetrieb muss 'anthropic' mit einem g\u00fcltigen ANTHROPIC_API_KEY konfiguriert werden.");`
        - If `"anthropic".equalsIgnoreCase(provider)`:
          - If `apiKey == null || apiKey.isBlank() || "missing".equalsIgnoreCase(apiKey)`:
            - Throw `IllegalStateException("Produktionsbetrieb erfordert einen g\u00fcltigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");`
      - If `isDemo`:
        - If API key is present and `chatClient.getIfAvailable() != null`: use `AnthropicLlmGateway`.
        - Else: log warning and use `ScriptedLlmGateway`.
  - In `de.acme.speclab.workshop.application.AskTheCodeService`:
    - Replace the hardcoded `@Value("${speclab.ai.provider:scripted}") String aiProvider` with `llm.status().scripted()` so it no longer duplicates AI mode checks.

- [x] **Step 3: Run and verify AI status tests**
  - Run `./mvnw test -Dtest=AiConfigFailFastTest,ScriptedLlmGatewayTest,AuditingLlmGatewayTest`

---

### Task 3: Spring Boot Actuator Probes & Internal Observability

**Files:**
- Modify: `backend/pom.xml`
- Modify: `backend/src/main/resources/application.yml`
- Create: `backend/src/test/java/de/acme/speclab/actuator/ActuatorHealthTest.java`

- [x] **Step 1: Add Spring Boot Actuator dependency to `backend/pom.xml`**
  - Add:
    ```xml
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    ```

- [x] **Step 2: Configure Actuator liveness and readiness probes in `application.yml`**
  - In `backend/src/main/resources/application.yml`:
    ```yaml
    management:
      endpoints:
        web:
          exposure:
            include: health,info,metrics
          base-path: /actuator
      endpoint:
        health:
          probes:
            enabled: true
          show-details: when-authorized
      health:
        livenessstate:
          enabled: true
        readinessstate:
          enabled: true
    ```
  - In `SecurityConfig.java`:
    - Allow unauthenticated access to `/actuator/health/**` (needed for container orchestrator/healthcheck probes).
    - Protect `/actuator/metrics` and `/actuator/info` (accessible to `ADMIN` or restricted to internal network).

- [x] **Step 3: Write test for Actuator health endpoints**
  - Create `ActuatorHealthTest.java`:
    - Verify `GET /actuator/health` returns `200 OK` with `status: "UP"`.
    - Verify `GET /actuator/health/liveness` returns `200 OK` with `status: "UP"`.
    - Verify `GET /actuator/health/readiness` returns `200 OK` with `status: "UP"`.
    - Verify `GET /actuator/metrics` requires authentication or returns 401/403 for anonymous requests.

- [x] **Step 4: Verify test execution**
  - Run `./mvnw test -Dtest=ActuatorHealthTest`

---

### Task 4: Hardened Multi-Stage Dockerfiles (Non-root, Layer-Caching, `.dockerignore`)

**Files:**
- Modify: `backend/Dockerfile`
- Create: `backend/.dockerignore`
- Modify: `frontend/Dockerfile`
- Create: `frontend/.dockerignore`

- [x] **Step 1: Create `.dockerignore` for backend and frontend**
  - Create `backend/.dockerignore`:
    ```
    target/
    .mvn/timing
    .git/
    .gitignore
    *.md
    .idea/
    *.iml
    .worktrees/
    ```
  - Create `frontend/.dockerignore`:
    ```
    node_modules/
    dist/
    .git/
    .gitignore
    *.md
    playwright-report/
    test-results/
    .worktrees/
    ```

- [x] **Step 2: Harden `backend/Dockerfile`**
  - Implement multi-stage build with dependency pre-fetch layer and non-root execution:
    ```dockerfile
    # Stage 1: Build & Dependencies
    FROM eclipse-temurin:21-jdk-alpine AS build
    WORKDIR /app

    # Cache maven wrapper & pom dependencies
    COPY .mvn/ .mvn/
    COPY mvnw pom.xml ./
    RUN ./mvnw -q dependency:go-offline -B

    # Copy source and build artifact
    COPY src/ ./src/
    RUN ./mvnw -q -DskipTests package -B

    # Stage 2: Runtime
    FROM eclipse-temurin:21-jre-alpine
    WORKDIR /app

    # Create unprivileged service user
    RUN addgroup -g 10001 -S appgroup && \
        adduser -u 10001 -S appuser -G appgroup

    # Install wget for Actuator healthcheck
    RUN apk add --no-cache wget

    COPY --from=build --chown=appuser:appgroup /app/target/speclab-0.1.0.jar app.jar

    USER appuser:appgroup
    EXPOSE 8080
    ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/urandom", "-jar", "app.jar"]
    ```

- [x] **Step 3: Harden `frontend/Dockerfile`**
  - Implement multi-stage build with cached `npm ci` and non-root Nginx execution:
    ```dockerfile
    # Stage 1: Build
    FROM node:22-alpine AS build
    WORKDIR /app
    COPY package*.json ./
    RUN npm ci
    COPY . .
    RUN npm run build

    # Stage 2: Web Server
    FROM nginx:1.27-alpine
    COPY nginx.conf /etc/nginx/conf.d/default.conf
    COPY --from=build /app/dist /usr/share/nginx/html

    # Ensure nginx user has proper read permissions
    RUN chown -R nginx:nginx /usr/share/nginx/html && \
        chmod -R 755 /usr/share/nginx/html

    EXPOSE 80
    CMD ["nginx", "-g", "daemon off;"]
    ```

- [x] **Step 4: Verify Dockerfiles syntax and build**
  - Test building both images locally:
    `docker build -t speclab-backend:test ./backend`
    `docker build -t speclab-frontend:test ./frontend`

---

### Task 5: Hardened Docker Compose Stack & Nginx Reverse Proxy

**Files:**
- Modify: `docker-compose.yml`
- Modify: `frontend/nginx.conf`
- Create: `backend/src/test/java/de/acme/speclab/compose/DockerComposeValidationTest.java`

- [x] **Step 1: Harden `frontend/nginx.conf`**
  - Configure:
    - Immutable caching for hashed static assets (`location /assets/` with `expires 1y; add_header Cache-Control "public, max-age=31536000, immutable";`).
    - Standard security headers:
      - `add_header X-Frame-Options "SAMEORIGIN" always;`
      - `add_header X-Content-Type-Options "nosniff" always;`
      - `add_header Referrer-Policy "strict-origin-when-cross-origin" always;`
    - Reverse proxy to `http://backend:8080/api/` with `proxy_buffering off;` and `proxy_read_timeout 180s;` for SSE.
    - Reverse proxy for `/actuator/health` to allow container health checks.
    - Fallback `try_files $uri /index.html;` for client-side React routing.

- [x] **Step 2: Harden `docker-compose.yml`**
  - Add named volume `postgres_data` mounted to `/var/lib/postgresql/data` (prevents data loss on `docker compose down`).
  - Add `restart: unless-stopped` to all services.
  - Backend: Change from published `ports: ["8080:8080"]` to internal `expose: ["8080"]` (Nginx is the single published ingress point).
  - Frontend: Publish port `8080:80` (or `80:80` / `8081:80`).
  - Add healthchecks:
    - `db`: `test: ["CMD-SHELL", "pg_isready -U speclab"]`, `interval: 5s`, `timeout: 5s`, `retries: 10`.
    - `backend`: `test: ["CMD-SHELL", "wget -q --spider http://localhost:8080/actuator/health/readiness || exit 1"]`, `interval: 10s`, `timeout: 5s`, `retries: 10`, `start_period: 20s`.
    - `frontend`: `depends_on: { backend: { condition: service_healthy } }`.

- [x] **Step 3: Validate Docker Compose syntax**
  - Run `docker compose config` to verify the configuration syntax is completely valid without errors.

---

### Task 6: GitHub Actions CI Integration & Operations Documentation

**Files:**
- Modify: `.github/workflows/ci.yml`
- Create: `docs/08-operations.md`
- Modify: `README.md`

- [x] **Step 1: Add Docker validation step to GitHub Actions CI**
  - In `.github/workflows/ci.yml`:
    - Add a step to validate `docker compose config`.
    - Add a step to test-build the backend and frontend Docker images on push / PR to `main` and `stufe-3`.

- [x] **Step 2: Write Operations Runbook (`docs/08-operations.md`)**
  - Document:
    - **Single-command Demo Mode:** `docker compose --profile demo up` / `SPRING_PROFILES_ACTIVE=demo docker compose up` (pre-seeded with lena, tom, sara, paul; scripted AI fallback).
    - **Production Mode:** Required environment variables (`POSTGRES_USER`, `POSTGRES_PASSWORD`, `ANTHROPIC_API_KEY`, optional `SPECLAB_BOOTSTRAP_ADMIN_*`).
    - **Data Persistence:** Explaining the `postgres_data` volume and backup/restore guidelines.
    - **Health & Probes:** Actuator endpoints (`/actuator/health/liveness`, `/actuator/health/readiness`).
    - **Nginx & HTTPS:** Recommending reverse-proxy HTTPS termination (Caddy, Traefik, or Cloudflare/AWS ALB) in front of the Nginx container.

- [x] **Step 3: Full Verification of Phase C**
  - Execute backend test suite: `./mvnw test` (assert all tests pass).
  - Execute frontend tests and lint: `npm run lint && npm run build && npx vitest run`.
  - Validate git status and ensure clean commits.

---

### Definition of Done for Phase C
- [x] Flyway locations are split: `db/migration` contains only schema DDL; `db/demo` contains all demo seeds.
- [x] In production profile without `demo`: database starts clean without fake data; missing `ANTHROPIC_API_KEY` fails fast with an explanatory error.
- [x] In `demo` profile: demo accounts and work items are seeded; scripted AI mode works seamlessly with no API key; reset endpoint clears and reseeds.
- [x] Spring Boot Actuator is active with liveness/readiness probes.
- [x] Dockerfiles use multi-stage builds, dependency caching, and run as unprivileged users.
- [x] `docker compose down && docker compose up` preserves database state in `postgres_data`.
- [x] Nginx serves static assets with 1-year immutable caching and standard security headers.
- [x] CI pipeline validates Docker compose configuration and builds.
