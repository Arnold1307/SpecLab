# SpecLab — Einstieg für neue Mitwirkende

SpecLab unterstützt Requirements Engineers, Product Owner und Business
Analysts beim Erstellen, Prüfen und Freigeben von Software-Spezifikationen.
Workshops, Qualitätschecks, Review und drei Workflow-Gates führen von einem
Feature zur freigegebenen Spec und zum Ticket-Plan.

## Status und Funktionen

Der Stand vom 18.12.2026 umfasst Spring Boot 4.2/Java 25, React 19 und
PostgreSQL mit Flyway. Dazu gehören Spec-Versionierung, deterministische
Qualitätsprüfungen, KI-gestützte Entwürfe, Rollen und projektbezogene Rechte,
Audit-Log, Jira-Adapter mit lokalen Fallbacks sowie Event-Outbox und
Lodestar-Event-Empfang. Die reale Jira-Sandbox-Validierung und eine echte
ACTOR-Zustellung sind noch offen; siehe [Roadmap](docs/07-roadmap.md) und
[Handoff-Notiz](docs/ACTOR-HANDOFF-OUTBOX.md).

## Architektur

Die React-Oberfläche wird durch Nginx ausgeliefert und leitet API-Aufrufe an
den modularen Spring-Boot-Monolithen weiter. Business-Module kommunizieren
über klar begrenzte Abhängigkeiten und Domain Events. PostgreSQL/Flyway hält
den Zustand; Anthropic-/Gateway-Aufrufe und externe Integrationen liegen hinter
Adaptern.

![Angemeldeter SpecLab-Arbeitsbereich mit synthetischem Demo-Ticket](docs/screenshots/ui.png)

Lokales Demo-Konto, Beispieldaten und Startdetails:
[docs/local-demo.md](docs/local-demo.md).

[Architekturübersicht](docs/overview.svg) ·
[Detailarchitektur](docs/02-architecture.md) ·
[Datenmodell](docs/03-database-schema.md) ·
[API-Referenz](docs/06-api-reference.md).

## Start und Konfiguration

Docker Desktop ist der empfohlene lokale Einstieg. Lege anhand `.env.example`
eine lokale `.env` an, setze die DB-Zugangsdaten und starte wie in der
[README-Schnellstartanleitung](README.md#start). Für KI-Funktionen wird ein
gültiger `ANTHROPIC_API_KEY` oder ein korrekt konfigurierter Gateway benötigt;
der Backend-Start schlägt fehl, wenn der gewählte Provider unvollständig
konfiguriert ist. Bootstrap-Admin-Zugangsdaten gehören nur in lokale Secrets,
nicht in versionierte Dateien. Betriebsmodi und alle Variablen:
[docs/08-operations.md](docs/08-operations.md).

## Tests

Backend: `./backend/mvnw verify` vom Repository-Root.
Frontend: `cd frontend` gefolgt von `npm run lint`, `npm test` und
`npm run build`. Playwright-E2E wird gegen das gebaute Frontend mit gemockter
API ausgeführt; Details und Voraussetzungen stehen in [CLAUDE.md](CLAUDE.md)
und [docs/04-development-guide.md](docs/04-development-guide.md).

## Lesepfad

Starte mit [README.md](README.md), lies danach
[docs/01-overview.md](docs/01-overview.md) und
[docs/02-architecture.md](docs/02-architecture.md). Für Regeln vor Änderungen
ist [CLAUDE.md](CLAUDE.md) verbindlich; weitere Einstiegspunkte im
[Dokumentationsindex](docs/README.md).

## Engineering-Leitfaden und Agenten

- [Engineering- und Spezifikationsleitfaden](docs/engineering-guide.md)
- [Agent-Anweisungen](AGENTS.md)
- [Skills](.agents/skills/) und [Agents](.agents/agents/)
