# Development Guide

## Prerequisites

- **Java 21** — For backend development
- **Node.js 22** — For frontend development
- **PostgreSQL 17** (optional) — Use Docker Compose instead
- **Docker & Docker Compose** — For containerized development
- **Git** — Version control

## Initial Setup

### 1. Clone Repository
```bash
git clone <repository-url>
cd SpecLab
```

### 2. Backend Setup

```bash
cd backend

# Build the project
./mvnw clean package

# Run tests
./mvnw test

# Run the application in demo mode (demo data + demo accounts, scripted AI, no API key needed)
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo

# ...or in production mode (requires a valid key, otherwise startup aborts)
ANTHROPIC_API_KEY=sk-ant-... ./mvnw spring-boot:run
```

The database must be running first (`docker compose up -d db`, see step 4).

**Expected Output**:
```
Started SpeclabApplication in 3.5 seconds
```

**Verify**:
- Backend runs on `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI schema: `http://localhost:8080/v3/api-docs`

### 3. Frontend Setup

```bash
cd frontend

# Install dependencies
npm install

# Run development server
npm run dev
```

**Expected Output**:
```
Local: http://localhost:5173
```

**Verify**: Open `http://localhost:5173` in browser. The Vite dev server proxies `/api` to `http://localhost:8080`.

**Log in**:
- Demo profile: `lena`, `tom`, `sara` or `paul` with password `speclab-demo` (`lena` is admin)
- Without demo profile: start the backend once with `SPECLAB_BOOTSTRAP_ADMIN_USERNAME`, `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` (min. 10 characters) and `SPECLAB_BOOTSTRAP_ADMIN_PERSONA`; further accounts via the admin page

### 4. Database Setup

#### Option A: Docker Compose (Recommended)
```bash
# Root directory — database only (for local backend/frontend development)
docker compose up -d db

# Or the full stack in containers (http://localhost:8081)
SPRING_PROFILES_ACTIVE=demo docker compose up -d --build      # demo mode
ANTHROPIC_API_KEY=sk-ant-... docker compose up -d --build     # production mode
```

The full stack starts:
- PostgreSQL on `127.0.0.1:5432` (named volume `postgres_data`, survives `down`)
- Backend inside the compose network only (port 8080 is not published)
- Frontend (Nginx) on `localhost:8081`, proxying `/api/` to the backend

**Access**:
```bash
# View logs
docker compose logs -f

# Connect to database
psql -h localhost -U speclab -d speclab -W

# Stop services (data is kept)
docker compose down

# Reset database (delete all data) — also required when switching between demo and production profile
docker compose down -v
```

See [Operations](./08-operations.md) for environment variables, backups and health probes.

#### Option B: Local PostgreSQL
```bash
# On macOS with Homebrew
brew install postgresql

# Start server
brew services start postgresql

# Create database
createdb -U postgres speclab

# Or use Docker just for database
docker run -d \
  -e POSTGRES_DB=speclab \
  -e POSTGRES_USER=speclab \
  -e POSTGRES_PASSWORD=speclab \
  -p 5432:5432 \
  postgres:17-alpine
```

## Build & Test Commands

### Backend (Maven)

```bash
cd backend

# Clean build
./mvnw clean package

# Run tests
./mvnw test

# Run specific test
./mvnw test -Dtest=PersonaApiTest

# Run specific test method
./mvnw test -Dtest=PersonaApiTest#testGetPersonas

# Skip tests during build
./mvnw package -DskipTests

# Check dependencies
./mvnw dependency:tree

# Format code
./mvnw spotless:apply  # if configured

# Run linting/verification
./mvnw verify

# Generate Spring Modulith documentation
./mvnw org.springframework.modulith:spring-modulith-maven-plugin:document
```

### Frontend (npm)

```bash
cd frontend

# Install/update dependencies
npm install

# Development server with HMR
npm run dev

# Production build
npm run build

# Preview production build
npm preview

# Lint code
npm run lint

# Run unit tests
npm run test

# Run e2e tests
npm run e2e

# Generate API types from OpenAPI schema
npm run api:gen
```

### Database

```bash
# Run Flyway migrations (automatic on app start)
./backend/mvnw flyway:migrate

# Validate schema against migrations
./backend/mvnw flyway:validate

# Clean database (destructive! only possible in profile demo, clean is disabled otherwise)
./backend/mvnw flyway:clean

# Info about applied migrations
./backend/mvnw flyway:info
```

## Development Workflow

### Creating a New Feature

#### 1. Backend: Create Domain Entity

File: `backend/src/main/java/de/acme/speclab/<module>/domain/<Entity>.java`

```java
@Entity
@Table(name = "your_table")
public class YourEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    @Column(nullable = false)
    private String name;
    
    // getters, setters, equals, hashCode
}
```

#### 2. Create Repository

File: `backend/src/main/java/de/acme/speclab/<module>/infrastructure/<Entity>Repository.java`

```java
@Repository
public interface YourEntityRepository extends JpaRepository<YourEntity, UUID> {
    List<YourEntity> findByName(String name);
}
```

#### 3. Create Service

File: `backend/src/main/java/de/acme/speclab/<module>/application/<Entity>Service.java`

```java
@Service
public class YourEntityService {
    private final YourEntityRepository repository;
    private final ApplicationEventPublisher publisher;
    
    public YourEntity create(String name) {
        YourEntity entity = new YourEntity(name);
        YourEntity saved = repository.save(entity);
        publisher.publishEvent(new YourEntityCreated(saved.getId()));
        return saved;
    }
}
```

#### 4. Create REST Controller

File: `backend/src/main/java/de/acme/speclab/<module>/api/<Entity>Controller.java`

```java
@RestController
@RequestMapping("/api/your-entities")
public class YourEntityController {
    private final YourEntityService service;
    
    @GetMapping
    public List<YourEntityView> list() {
        return service.findAll()
            .stream()
            .map(YourEntityView::from)
            .toList();
    }
    
    @PostMapping
    public YourEntityView create(@RequestBody CreateRequest req) {
        YourEntity entity = service.create(req.name());
        return YourEntityView.from(entity);
    }
}
```

#### 5. Create DTOs

File: `backend/src/main/java/de/acme/speclab/<module>/api/Dtos.java`

```java
record CreateRequest(String name) {}

record YourEntityView(
    UUID id,
    String name
) {
    static YourEntityView from(YourEntity entity) {
        return new YourEntityView(entity.getId(), entity.getName());
    }
}
```

#### 6. Create Tests

File: `backend/src/test/java/de/acme/speclab/<module>/<Entity>Test.java`

```java
@SpringBootTest
class YourEntityTest {
    @Autowired private YourEntityService service;
    @Autowired private YourEntityRepository repository;
    
    @Test
    void shouldCreateEntity() {
        YourEntity entity = service.create("Test");
        
        assertThat(entity.getId()).isNotNull();
        assertThat(entity.getName()).isEqualTo("Test");
        assertThat(repository.findById(entity.getId())).isPresent();
    }
}
```

#### 7. Update Frontend

```bash
cd frontend

# Generate API types
npm run api:gen

# Create component
# src/pages/YourEntities/index.tsx
import { useQuery } from '@tanstack/react-query';
import { client } from '@/lib/api';

export function YourEntitiesPage() {
    const { data = [] } = useQuery({
        queryKey: ['your-entities'],
        queryFn: () => client.GET('/api/your-entities'),
    });
    
    return (
        <div>
            {data.map(item => (
                <div key={item.id}>{item.name}</div>
            ))}
        </div>
    );
}
```

### Debugging

#### Backend Logs
```bash
# Run with debug logging
./backend/mvnw spring-boot:run -Dspring-boot.run.arguments="--logging.level.de.acme.speclab=DEBUG"

# View logs in Docker
docker compose logs -f backend
```

#### Frontend Console
```bash
# Check browser console for errors
# http://localhost:5173

# Vite debug output
export DEBUG='vite:*'
npm run dev
```

#### Database Queries
```bash
# Enable SQL logging
# Add to application.yml:
spring:
  jpa:
    show-sql: true
    properties:
      hibernate:
        format_sql: true

# Or via environment variable
SPRING_JPA_SHOW_SQL=true ./backend/mvnw spring-boot:run
```

#### Connect to Database Directly
```bash
# Using psql
psql -h localhost -U speclab -d speclab

# Using database client (e.g., DBeaver, IntelliJ)
# Host: localhost
# Port: 5432
# Database: speclab
# User: speclab
# Password: speclab
```

## Testing

### Unit Tests

```bash
cd backend

# Run all tests
./mvnw test

# Run tests in a module
./mvnw test -Dtest=de/acme/speclab/persona/**

# Run with coverage
./mvnw test jacoco:report
```

### Integration Tests

```bash
# Uses Testcontainers (starts real PostgreSQL)
./mvnw test -Dtest=*Test

# View test output
# Look for:
# - "Starting PostgreSQL container"
# - "Test passed"
# - "Stopping PostgreSQL container"
```

### E2E Tests

```bash
cd frontend

# Run all e2e tests
npm run e2e

# Run specific test file
npm run e2e -- stufe1.spec.ts

# Against another URL (default http://localhost:8081, stack in demo mode)
SPECLAB_URL=http://localhost:5173 npm run e2e

# Run in UI mode
npx playwright test --ui

# Debug mode
npx playwright test --debug
```

### Test Fixtures

Demo data comes from the `db/demo` migrations and is only available in profile `demo`.

To reset it, log in as an admin (`lena`) and use "Demo zurücksetzen" on the demo page. Via API this is
`POST /api/demo/reset` with an admin session and CSRF header (see [API Reference](./06-api-reference.md#authentication));
outside the demo profile the route returns `404`. The reset ends all sessions.

Backend tests log in via the helpers `DemoLogin` / `AsPersona` instead of sending headers.

## Code Quality

### Linting

```bash
cd frontend

# Run Oxlint
npm run lint

# Fix lint issues (if auto-fixable)
npm run lint -- --fix
```

### Code Formatting

```bash
# Backend: Use IDE (IntelliJ, VSCode with Spring Boot Extensions)
# IntelliJ: Code → Reformat Code (Ctrl+Alt+L)

# Frontend: Use Prettier via ESLint
cd frontend
npm run lint -- --fix
```

### Type Checking

```bash
cd backend
./backend/mvnw clean build  # Type checking via Java compiler

cd frontend
npx tsc --noEmit  # TypeScript type checking
```

## Environment Variables

### Backend

| Variable | Purpose |
|----------|---------|
| `DB_HOST` | Database host (default `localhost`, `db` in Compose) |
| `SPRING_PROFILES_ACTIVE` | `demo` for demo data/accounts and scripted AI; empty = production |
| `ANTHROPIC_API_KEY` | Required outside `demo` — startup aborts if missing |
| `SPECLAB_AI_PROVIDER` | `anthropic` (default) or `scripted` (only allowed in `demo`) |
| `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD` / `_PERSONA` | First admin account in non-demo installations |
| `SPRING_JPA_SHOW_SQL` | `true` to log SQL |

### Frontend

No environment variables are needed: in development the Vite dev server proxies `/api` to `http://localhost:8080`
(`vite.config.ts`), in Compose Nginx proxies `/api/` to the backend (`nginx.conf`). The API client uses relative URLs.

### Docker Compose

`docker-compose.yml` passes `ANTHROPIC_API_KEY`, `SPECLAB_AI_PROVIDER` and `SPRING_PROFILES_ACTIVE` through from the
shell. Full list and examples: [Operations](./08-operations.md).

## Common Issues & Solutions

### Issue: "Cannot find symbol" in backend
**Solution**: Run `./backend/mvnw clean compile` to regenerate generated files.

### Issue: Frontend can't connect to backend
**Solution**: 
- Ensure backend is running on `http://localhost:8080` (dev) or the backend container is `healthy` (`docker compose ps`)
- Check the proxy in `frontend/vite.config.ts` (dev) or `frontend/nginx.conf` (Compose)

### Issue: Every API call returns 401 / 403
**Solution**:
- `401`: not logged in or session expired (30 min) — log in again
- `403` on POST/PUT/PATCH/DELETE: missing CSRF header `X-XSRF-TOKEN`; use the `apiFetch` client, which sends it automatically
- `403` on `/api/admin/**`: account is not an admin

### Issue: Backend does not start — "Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY"
**Solution**: Set `ANTHROPIC_API_KEY` or start with profile `demo`.

### Issue: "Detected resolved migration not applied to database"
**Solution**: The database was created with the other profile (demo vs. production). Recreate it: `docker compose down -v`.

### Issue: Testcontainers fails to start PostgreSQL
**Solution**:
- Ensure Docker is running
- Check disk space
- Review Docker logs: `docker ps -a`

### Issue: "port 5432 already in use"
**Solution**:
```bash
# Kill existing process on port 5432
# macOS/Linux:
lsof -ti :5432 | xargs kill -9

# Windows:
netstat -ano | findstr :5432
taskkill /PID <PID> /F

# Or change Docker port mapping
docker-compose.yml:
  ports: ["5433:5432"]
```

### Issue: Module boundary violation (Spring Modulith)
**Solution**: 
- Don't use `@Autowired` to inject beans from other modules
- Use `ApplicationEventPublisher` to publish domain events
- Other modules listen via `@EventListener`
- Run `./backend/mvnw org.springframework.modulith:spring-modulith-maven-plugin:document` to diagnose

### Issue: API types out of sync with backend
**Solution**:
```bash
cd frontend

# Ensure backend is running
# Regenerate types
npm run api:gen

# Commit generated file
git add src/api/schema.d.ts
```

## IDE Setup

### IntelliJ IDEA

**Plugins**:
- Spring Boot (built-in)
- Kubernetes (optional)
- Database Tools (built-in)

**Configuration**:
- Mark `backend/src/main/java` as Sources Root
- Mark `frontend/src` as Sources Root
- Create a run configuration with active profile `demo` for local development

### VSCode

**Extensions**:
- Extension Pack for Java
- Spring Boot Extension Pack
- Spring Data JPA Database Browser (optional)
- REST Client (for API testing)

**Settings**:
```json
{
  "java.home": "/path/to/java21",
  "[typescript]": {
    "editor.formatOnSave": true
  }
}
```

## Performance Tips

1. **Development Build**: Use `npm run dev` for faster feedback (no minification)
2. **Skip Tests**: Use `./backend/mvnw package -DskipTests` for faster builds
3. **Incremental Compilation**: IDEA/VSCode recompile on save automatically
4. **React DevTools**: Use React Developer Tools browser extension
5. **Network Tab**: Chrome DevTools Network tab to monitor API calls

## Continuous Integration

GitHub Actions (`.github/workflows/ci.yml`) runs on every push to `main`/`stufe-3` and on every pull request:
- **backend** — `./backend/mvnw -B verify` (all tests with Testcontainers), only when `backend/` changed
- **frontend** — `npm ci`, `npm run lint`, `npm run build`, `npm run test`, only when `frontend/` changed
- **docker** — `docker compose config -q` and building both images

There is no deployment step. The Playwright E2E suite needs a running stack and is not part of CI yet.

**To run locally**:
```bash
# Run all checks (backend)
./backend/mvnw verify

# Run all checks (frontend)
cd frontend && npm run lint && npm run test && npm run build
```

---

Next: See **[Code Quality & Standards](./05-code-quality.md)** for coding guidelines.
