---
name: spring-modulith-module
description: Add or change a SpecLab backend capability while preserving Spring Modulith boundaries, layered design, security, migrations, and tests.
---

# Spring Modulith module work

1. Locate the owning top-level package in `backend/src/main/java/de/acme/speclab/` and inspect its public root types and neighboring tests.
2. Keep business rules in the owning module. Use `domain/`, `application/`, `infrastructure/`, and `api/` according to existing module patterns.
3. For cross-module collaboration, depend only on the other module's public root API or communicate with a domain event. Do not import its `api`, `application`, `domain`, or `infrastructure` implementation subpackages.
4. Use `CurrentPersona` and existing access services for identity and authorization. Check status codes and not-found behavior against the established API conventions.
5. For schema changes, add a new Flyway migration after checking the latest migration filename. Never edit an already-applied migration.
6. Add focused tests for domain rules, API authorization/validation, persistence, and module boundaries as relevant. Reuse `AsPersona` for authenticated MockMvc requests.
7. Run the narrow relevant Maven tests, then broader verification when the change scope warrants it. Record exact commands and results.

Do not add new shared abstractions or module dependencies without a concrete use case.
