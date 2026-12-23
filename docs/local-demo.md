# SpecLab: lokale Demo

Spezifikations-, Architektur- und Entwicklungsregeln: [Engineering-Leitfaden](engineering-guide.md).

Der Golden-Path-Seed erstellt den Demo-Nutzer `tom` nur mit dem Spring-Profil
`golden-path`; ohne Passwort-Override gilt `golden-path-demo`. Die Standard-
Compose-Konfiguration aktiviert dieses Profil nicht. Der Seed laeuft nur, wenn
zusaetzlich `SPECLAB_DEMO_SEED=true` gesetzt ist (Standard: aus), damit Demo-Konten
im Live-Betrieb nicht entstehen. Fuer einen lokalen Backend-
Start setze `SPRING_PROFILES_ACTIVE=golden-path` und `SPECLAB_DEMO_SEED=true` und starte `./mvnw
spring-boot:run` aus `backend/` (PowerShell: `$env:SPRING_PROFILES_ACTIVE =
'golden-path'; $env:SPECLAB_DEMO_SEED = 'true'; .\mvnw.cmd spring-boot:run`). Das Konto gehoert zur Rolle `Dev`;
nutze es nur mit einer isolierten lokalen Demo-Datenbank.

Damit eine eingereichte Spec automatisch in die Freigabe wechselt, zusaetzlich
`SPECLAB_WORKFLOW_AUTO_APPROVE=true` setzen (Standard: aus). Beispieltickets legt
`bash scripts/demo-data.sh` an.

![SpecLab-Startseite „Mein Tag“ mit synthetischen Demo-Tickets](screenshots/ui.png)

Der Screenshot vom 23.12.2026 zeigt das Demo-Konto `admin`. Alle Seiten:
[screenshots/app](screenshots/app/README.md). Fuer Docker-Profile, Datenbank und
Bootstrap-Konfiguration siehe [Betrieb](08-operations.md) und
[README-Anmeldung](../README.md#anmeldung).
