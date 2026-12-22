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

Das Screenshot-Ticket `Demo: Passwortwechsel vereinfachen` wurde manuell in der
lokalen Instanz erstellt und ist kein Bestandteil des Seeds. Zum Nachstellen in
der Anwendung **Neu anlegen** und **Neues Ticket anlegen** waehlen; die
Ticketnummer kann je nach Datenbank abweichen. Die Beschreibung ist synthetisch
und enthaelt keine echten Projekt- oder Nutzerdaten.

![Angemeldeter SpecLab-Arbeitsbereich mit synthetischem Demo-Ticket](screenshots/ui.png)

Der Screenshot zeigt den angemeldeten Arbeitsbereich und ein ausgewaehltes
Demo-Ticket, keine Login-Seite. Fuer Docker-Profile, Datenbank und
Bootstrap-Konfiguration siehe [Betrieb](08-operations.md) und
[README-Anmeldung](../README.md#anmeldung).

Der isolierte Screenshot-Stack ist inzwischen gestoppt; sein benanntes
PostgreSQL-Volume mit dem lokalen Testkonto und Ticket bleibt erhalten.
`docker compose down -v` wuerde diese Daten loeschen.
