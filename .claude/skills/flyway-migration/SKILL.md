---
name: flyway-migration
description: "SpecLab-Schema ändern – neue Flyway-Migration, Spalte, Tabelle, Index, JPA-Entity, Test-Fixture; auch bei doppelter Versionsnummer."
---

# Flyway migration

1. Take the next free version across **all three** places: `backend/src/main/resources/db/migration`, `backend/src/test/resources/db/fixtures`, and open branches. Versions are shared, so a fixture can already own a number (V29 does).
2. Add a new file; leave applied migrations untouched.
3. Keep demo or test rows out of `db/migration`. Fixtures belong to the test folder.
4. Stay compatible with the previous release: add nullable or defaulted columns first, drop later. `NOT NULL` on existing rows needs a backfill in the same file.
5. Personal data in a new column also needs a rule in the `retention` module; a new audited action needs an `audit` entry.
6. Update the entity and the `CLAUDE.md` line that names the next version.

Done when `ProductionFlywayMigrationTest`, `SchemaTest` and `ModularityTest` pass with Docker running.
