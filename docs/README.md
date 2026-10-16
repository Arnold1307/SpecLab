# SpecLab Documentation

Welcome to SpecLab documentation. This folder contains comprehensive guides for understanding, developing, and maintaining the SpecLab project.

## Contents

- **[Overview](./01-overview.md)** — Project vision, goals, and high-level description
- **[Architecture](./02-architecture.md)** — System design, module structure, and design patterns
- **[Database Schema](./03-database-schema.md)** — Data models, relationships, and schema details
- **[Development Guide](./04-development-guide.md)** — Setup, build, test, and debugging instructions
- **[Code Quality & Standards](./05-code-quality.md)** — Clean code principles, coding standards, and best practices
- **[API Reference](./06-api-reference.md)** — REST API endpoints and integration points
- **[Next Steps & Roadmap](./07-roadmap.md)** — Planned features, improvements, and architectural enhancements

## Quick Start

1. **For new developers**: Start with [Overview](./01-overview.md) then [Development Guide](./04-development-guide.md)
2. **For architecture questions**: See [Architecture](./02-architecture.md)
3. **For coding guidelines**: See [Code Quality & Standards](./05-code-quality.md)
4. **For data structure**: See [Database Schema](./03-database-schema.md)
5. **For API details**: See [API Reference](./06-api-reference.md)

## Tech Stack Summary

| Layer | Technology |
|-------|-----------|
| **Frontend** | React 19 + TypeScript + Vite + Tailwind CSS |
| **Backend** | Spring Boot 4.1.1 + Java 21 + Spring Modulith |
| **Database** | PostgreSQL 17 + Flyway migrations |
| **AI** | Anthropic Claude API via Spring AI |
| **Testing** | JUnit 5, Testcontainers, Playwright, Vitest |
| **Container** | Docker & Docker Compose |

## Key Concepts

- **Spring Modulith**: Modular monolith architecture with module boundaries
- **Event-Driven**: Domain events enable cross-module communication
- **Domain-Driven Design**: Each module has domain, application, and infrastructure layers
- **OpenAPI/TypeScript**: Frontend types generated from backend OpenAPI schema
- **Specification Lifecycle**: Draft → In Review → Approved → Released with AI-powered assistance
