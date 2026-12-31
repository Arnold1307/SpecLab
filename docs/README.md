# SpecLab Documentation

Welcome to SpecLab documentation. This folder contains comprehensive guides for understanding, developing, and maintaining the SpecLab project.

## Contents

- **[Contributor Introduction](../INTRODUCTION.md)** — onboarding and first-run guide
- **[Architecture Overview](./overview.svg)** — high-level application and event flow
- **[Authenticated local demo](./local-demo.md)** — test user, synthetic ticket, and signed-in UI screenshot
- **[Overview](./01-overview.md)** — Project vision, goals, and high-level description
- **[Architecture](./02-architecture.md)** — System design, module structure, and design patterns
- **[Database Schema](./03-database-schema.md)** — Data models, relationships, and schema details
- **[Development Guide](./04-development-guide.md)** — Setup, build, test, and debugging instructions
- **[Code Quality & Standards](./05-code-quality.md)** — Clean code principles, coding standards, and best practices
- **[API Reference](./06-api-reference.md)** — REST API endpoints and integration points
- **[Next Steps & Roadmap](./07-roadmap.md)** — Planned features, improvements, and architectural enhancements
- **[Operations](./08-operations.md)** — Betriebsarten, Umgebungsvariablen, Backups, Health-Probes (German)
- **[Load Test](./LOAD_TEST.md)** — k6 load test
- **[Verbesserungen und Befunde](./09-verbesserungen-und-befunde.md)** — aktueller technischer Audit, Dependency-Stand und offene Risiken
- **[Qualität und Wartungswelle (0.1.1)](./superpowers/plans/2026-10-25-speclab-qualitaet-und-wartung.md)** — aktueller Doing-Stand, fachliche Qualitätsregeln, Dependency-Entscheidungen und priorisierte Features
- **[SDD Concept](./01.1_SDD_Spec_Driven_v10.md)** — Spec-driven development concept behind SpecLab
- **Plans & Designs** — `superpowers/plans/` and `superpowers/specs/` (implementation plans and design specs per stage)

## Quick Start

1. **For new developers**: Start with [Overview](./01-overview.md) then [Development Guide](./04-development-guide.md)
2. **For architecture questions**: See [Architecture](./02-architecture.md)
3. **For coding guidelines**: See [Code Quality & Standards](./05-code-quality.md)
4. **For data structure**: See [Database Schema](./03-database-schema.md)
5. **For API details**: See [API Reference](./06-api-reference.md)
6. **For running it**: See [Operations](./08-operations.md)

## Tech Stack Summary

| Layer | Technology |
|-------|-----------|
| **Frontend** | React 19 + TypeScript + Vite + Tailwind CSS |
| **Backend** | Spring Boot 4.2.0 + Java 25 + Spring Modulith |
| **Database** | PostgreSQL 17 + Flyway migrations |
| **AI** | Spring AI 2.1.0 + Anthropic or configured gateway |
| **Security** | Spring Security + Spring Session JDBC |
| **Testing** | JUnit 5, Testcontainers, Playwright, Vitest |
| **Container** | Docker & Docker Compose, Nginx |
| **CI** | GitHub Actions |

## Key Concepts

- **Spring Modulith**: Modular monolith architecture with module boundaries
- **Event-Driven**: Domain events enable cross-module communication
- **Domain-Driven Design**: Each module has domain, application, and infrastructure layers
- **OpenAPI/TypeScript**: Frontend types generated from backend OpenAPI schema
- **Specification Lifecycle**: Draft → In Review → Approved → Released with AI-powered assistance
