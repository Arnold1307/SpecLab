# Code Quality & Standards

## Clean Code Principles

SpecLab follows these clean code practices to maintain a healthy, maintainable codebase:

## Backend (Java)

### 1. Naming Conventions

**Classes**:
- **Domain entities**: `Persona`, `WorkItem`, `SpecVersion` (nouns, singular)
- **Services**: `PersonaService`, `SpecificationService` (Service suffix)
- **Controllers**: `PersonaController`, `SpecController` (Controller suffix)
- **Repositories**: `PersonaRepository` (Repository suffix)
- **DTOs**: `CreatePersonaRequest`, `PersonaResponse` (clear suffix)
- **Events**: `PersonaCreated`, `SpecApproved` (past tense for events)
- **Exceptions**: `NotFoundException`, `DomainRuleViolation` (Exception suffix optional)

**Methods**:
- `get*()` — Returns a value
- `find*()` — Searches (may return empty/null)
- `create*()` — Factory/builder methods
- `publish*()` — Sends events
- `validate*()` — Checks constraints

**Variables**:
- `camelCase` for local variables
- `private final` for dependencies
- Avoid single-letter names except loop variables

### 2. Class Structure

```java
@Entity
@Table(name = "persona")
public class Persona {
    // 1. Constants
    public static final int MAX_NAME_LENGTH = 80;
    
    // 2. Static fields
    // (rarely used)
    
    // 3. Fields
    @Id
    private String id;
    
    @Column(nullable = false)
    private String name;
    
    // 4. Constructors
    public Persona() {}
    
    public Persona(String id, String name) {
        this.id = id;
        this.name = name;
    }
    
    // 5. Public methods
    public boolean isValid() {
        return name != null && name.length() <= MAX_NAME_LENGTH;
    }
    
    // 6. Private methods
    private void validateName() {
        if (name.isEmpty()) {
            throw new DomainRuleViolation("Name cannot be empty");
        }
    }
    
    // 7. Getters/Setters
    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    
    // 8. equals(), hashCode(), toString()
    @Override
    public boolean equals(Object o) { ... }
    
    @Override
    public int hashCode() { ... }
    
    @Override
    public String toString() { ... }
}
```

### 3. Method Length

- **Target**: 15-30 lines per method
- **Maximum**: 50 lines (before considering refactor)
- **Principle**: One responsibility per method

**Too Long**:
```java
public void processSpecification(UUID specId) {
    // 80 lines of business logic...
}
```

**Better**:
```java
public void processSpecification(UUID specId) {
    SpecVersion spec = loadSpec(specId);
    validateSpec(spec);
    generateRequirements(spec);
    publishEvent(new SpecProcessed(specId));
}

private void validateSpec(SpecVersion spec) { ... }
private void generateRequirements(SpecVersion spec) { ... }
```

### 4. Dependency Injection

**Prefer**:
```java
@Service
public class PersonaService {
    private final PersonaRepository repository;
    private final ApplicationEventPublisher publisher;
    
    // Constructor injection (final fields)
    public PersonaService(PersonaRepository repository,
                         ApplicationEventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }
}
```

**Avoid**:
```java
@Service
public class PersonaService {
    @Autowired  // Field injection
    private PersonaRepository repository;
}
```

### 5. Exception Handling

**Use checked exceptions for recoverable errors**:
```java
public SpecVersion findSpec(UUID id) throws NotFoundException {
    return repository.findById(id)
        .orElseThrow(() -> new NotFoundException("Spec not found"));
}
```

**Use runtime exceptions for programmer errors**:
```java
if (name == null) {
    throw new IllegalArgumentException("Name cannot be null");
}
```

**Never swallow exceptions**:
```java
// Bad
try {
    doSomething();
} catch (Exception e) {
    // Silence!
}

// Good
try {
    doSomething();
} catch (IOException e) {
    log.error("Failed to load spec", e);
    throw new SpecLoadException(e);
}
```

### 6. Collections & Streams

**Use immutable collections for results**:
```java
public List<Persona> findAll() {
    return repository.findAll()
        .stream()
        .map(p -> new PersonaView(p.getId(), p.getName()))
        .toList();  // Immutable
}
```

**Use streams for transformations**:
```java
List<String> names = personas.stream()
    .map(Persona::getName)
    .filter(name -> !name.isEmpty())
    .sorted()
    .toList();
```

**Avoid nested streams** (favor intermediate variables):
```java
// Good
List<String> engineers = personas.stream()
    .filter(p -> p.getRole() == Role.RE)
    .map(Persona::getName)
    .toList();

// Avoid (harder to read)
personas.stream()
    .filter(p -> p.getRole() == Role.RE)
    .map(Persona::getName)
    .filter(name -> name.length() > 5)
    .map(String::toUpperCase)
    .collect(toList());
```

### 7. Records for DTOs

```java
// Use records for immutable value objects
public record PersonaView(
    String id,
    String name,
    String role
) {
    // Constructor validation
    public PersonaView {
        if (id == null) throw new IllegalArgumentException("id required");
    }
    
    // Static factory
    public static PersonaView from(Persona persona) {
        return new PersonaView(persona.getId(), persona.getName(), 
                              persona.getRole().name());
    }
}
```

### 8. Testing

**Unit Tests**:
```java
@Test
void shouldCreatePersona() {
    // Given
    String id = "lena";
    String name = "Lena Müller";
    
    // When
    Persona persona = new Persona(id, name);
    
    // Then
    assertThat(persona.getName()).isEqualTo(name);
}
```

**Integration Tests** (use `@SpringBootTest`):
```java
@SpringBootTest
class PersonaServiceTest {
    @Autowired private PersonaService service;
    @Autowired private PersonaRepository repository;
    
    @Test
    void shouldPersistPersona() {
        Persona saved = service.create("lena", "Lena Müller");
        assertThat(repository.findById("lena")).isPresent();
    }
    
    @DynamicPropertySource
    static void datasourceConfig(DynamicPropertyRegistry registry) {
        // Testcontainers configuration
    }
}
```

### 9. Comments

**Write comments for WHY, not WHAT**:

```java
// Bad: Just describes what the code does
// Increment counter
counter++;

// Good: Explains why
// Retry count must exceed threshold before giving up
if (++retryCount > MAX_RETRIES) {
    throw new TimeoutException();
}
```

**Avoid obvious comments**:
```java
// Bad
// Get the user's name
String name = user.getName();

// Good: Only when non-obvious
// Use getDisplayName which includes honorifics for formal contexts
String name = user.getDisplayName();
```

### 10. Constants

```java
// Group related constants in classes
public class SpecConstants {
    public static final int MAX_TITLE_LENGTH = 200;
    public static final int MIN_TITLE_LENGTH = 5;
    public static final String DEFAULT_STATUS = "DRAFT";
}

// Or use enums for controlled values
public enum SpecStatus {
    DRAFT, IN_REVIEW, APPROVED, ARCHIVED;
}
```

## Frontend (TypeScript/React)

### 1. Component Naming

```typescript
// Functional components
export function PersonaCard({ persona }: Props) { ... }

// Use PascalCase
// filename: PersonaCard.tsx
```

### 2. Component Structure

```typescript
import React from 'react';
import { useQuery } from '@tanstack/react-query';

interface Props {
    personaId: string;
    onSelect?: (id: string) => void;
}

export function PersonaCard({ personaId, onSelect }: Props) {
    // 1. Hooks (fetch data, state, effects)
    const { data: persona } = useQuery({
        queryKey: ['persona', personaId],
        queryFn: () => fetchPersona(personaId),
    });
    
    const [isExpanded, setIsExpanded] = React.useState(false);
    
    // 2. Derived state/calculations
    const displayName = persona?.name ?? 'Unknown';
    
    // 3. Event handlers
    const handleSelect = () => {
        onSelect?.(personaId);
    };
    
    // 4. Render
    return (
        <div onClick={handleSelect}>
            <h3>{displayName}</h3>
            {isExpanded && <p>{persona?.description}</p>}
        </div>
    );
}
```

### 3. Props & Type Safety

```typescript
// Use interfaces for props
interface PersonaListProps {
    personas: Persona[];
    onSelect: (id: string) => void;
    isLoading?: boolean;
}

export function PersonaList({ personas, onSelect, isLoading = false }: PersonaListProps) {
    // Implementation
}

// Or use const with satisfies (newer TypeScript)
const personaCard = {
    title: 'Select Persona',
    // Will get type checking
} satisfies CardProps;
```

### 4. Hook Organization

**Extract complex logic into custom hooks**:
```typescript
// hooks/usePersonaList.ts
export function usePersonaList() {
    const { data = [] } = useQuery({
        queryKey: ['personas'],
        queryFn: fetchPersonas,
    });
    
    const selected = React.useState<string>('');
    
    return { personas: data, selected };
}

// Usage
function PersonaList() {
    const { personas, selected } = usePersonaList();
    // ...
}
```

### 5. State Management

**Keep state local** when possible:
```typescript
function PersonaFilter() {
    const [filterRole, setFilterRole] = React.useState<Role>('RE');
    // State lives here
    
    return <RoleSelector value={filterRole} onChange={setFilterRole} />;
}
```

**Use React Query for server state**:
```typescript
function PersonasList() {
    const { data: personas } = useQuery({
        queryKey: ['personas'],
        queryFn: fetchPersonas,
    });
    // React Query handles caching, refetching, etc.
}
```

### 6. Conditional Rendering

```typescript
// Prefer early returns and ternary for simple cases
function PersonaCard({ persona }: Props) {
    if (!persona) return <div>Loading...</div>;
    
    return (
        <div>
            <h3>{persona.name}</h3>
            {persona.role === 'RE' && <Badge>Requirements Engineer</Badge>}
        </div>
    );
}
```

### 7. File Organization

```
src/
├── pages/
│   └── Personas/
│       ├── index.tsx         # Page component
│       ├── PersonaList.tsx   # Feature subcomponent
│       └── PersonaCard.tsx   # Reusable component
├── components/
│   ├── Form/
│   │   ├── TextInput.tsx
│   │   └── Select.tsx
│   ├── Dialog/
│   │   └── ConfirmDialog.tsx
│   └── Layout/
│       └── Header.tsx
├── hooks/
│   ├── usePersona.ts
│   └── useWorkItems.ts
├── lib/
│   ├── api.ts               # API client
│   ├── cn.ts                # Utility: class names
│   └── format.ts            # Formatting helpers
└── App.tsx
```

### 8. API Calls

```typescript
// Use generated OpenAPI client for type safety
import { createClient } from 'openapi-fetch';
import type { paths } from '@/api/schema';

const client = createClient<paths>({ baseUrl: 'http://localhost:8080' });

async function fetchPersona(id: string) {
    const { data, error } = await client.GET('/api/personas/{id}', {
        params: { path: { id } }
    });
    
    if (error) throw new Error('Failed to fetch');
    return data;
}
```

### 9. Error Handling

```typescript
function PersonaList() {
    const { data, error, isError } = useQuery({
        queryKey: ['personas'],
        queryFn: fetchPersonas,
    });
    
    if (isError) {
        return <ErrorBoundary error={error} />;
    }
    
    // Render data
}
```

### 10. TypeScript

```typescript
// Avoid 'any'
// Bad
function processPersona(persona: any) { ... }

// Good
function processPersona(persona: Persona) { ... }

// Use strict mode
// tsconfig.json
{
    "compilerOptions": {
        "strict": true,
        "noImplicitAny": true,
        "strictNullChecks": true
    }
}
```

## Code Review Checklist

### Backend
- [ ] No `@Autowired` field injection (use constructor)
- [ ] Method length ≤ 50 lines
- [ ] No cross-module direct dependencies (use events)
- [ ] Tests provided for new logic
- [ ] DTOs/Records used for API responses
- [ ] Proper exception handling
- [ ] No commented-out code
- [ ] Clear method and variable names

### Frontend
- [ ] Component < 100 lines (consider split)
- [ ] Props typed (no `any`)
- [ ] Event handlers prefixed with `handle*`
- [ ] API calls wrapped in `useQuery`/`useMutation`
- [ ] No direct DOM manipulation
- [ ] Accessibility attributes (`aria-*`, `role`)
- [ ] No console.log in production code
- [ ] Tests for complex logic

## Linting & Formatting

### Backend
```bash
# Format with IDE (IntelliJ Ctrl+Alt+L)
./backend/mvnw clean verify
```

### Frontend
```bash
# Lint and auto-fix
npm run lint -- --fix

# TypeScript check
npx tsc --noEmit
```

## Performance Guidelines

### Backend
- Use `@Transactional(readOnly = true)` for query methods
- Avoid N+1 queries (use `@Query` or fetch strategies)
- Cache responses when appropriate
- Use pagination for large result sets

### Frontend
- Lazy load routes with React Router
- Memoize expensive components with `React.memo`
- Use `useMemo` for expensive calculations
- Defer non-critical updates

---

Next: See **[API Reference](./06-api-reference.md)** for endpoint documentation.
