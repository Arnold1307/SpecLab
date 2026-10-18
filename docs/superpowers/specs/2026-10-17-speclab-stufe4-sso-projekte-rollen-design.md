# SpecLab Stufe 4 — SSO, Projekte & Rollen

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 1 (SSO, Projekte), Welle 3 (SCIM)

---

## 1. Problem

- **Login:** Es gibt nur eigene Benutzerkonten (`app_users`, BCrypt). In Unternehmen verlangt IT-Security fast immer den Firmen-Login (Entra ID, Keycloak, ADFS) mit MFA, zentralem Sperren beim Austritt und ohne zusätzliche Passwörter.
- **Eine Instanz, ein Team:** Alle Work Items, Personas und Workflows liegen in einem gemeinsamen Raum. Ein zweites Team sieht alles vom ersten, Freigaberechte gelten global.
- **Rollen:** Die Domänenrolle (`RE`, `DEV`, `QA`, `PO`) hängt fest an der Persona und damit am Konto. In der Praxis ist jemand im Projekt A Requirements Engineer und im Projekt B nur lesend dabei.
- **Maschinenzugriff:** Es gibt keine API-Tokens. CI-Pipelines, Coding-Agents (Spec 3) oder Skripte können nicht sauber authentifiziert zugreifen.

## 2. Ziele

1. Anmeldung über OIDC mit einem Unternehmens-Identitätsanbieter; lokale Konten bleiben nur für Demo und Notfall-Admin.
2. **Projekte** als Arbeitsraum: Work Items, Workflows, Integrationen und KI-Richtlinien gehören zu genau einem Projekt.
3. **Rollen pro Projekt**: Mitgliedschaft mit Domänenrolle(n) je Projekt; Gruppen aus dem Identitätsanbieter können Mitgliedschaften automatisch vergeben.
4. **Persönliche und technische API-Tokens** mit Ablaufdatum und eingeschränktem Umfang.
5. Optional (Welle 3): **SCIM 2.0** für automatisches Anlegen und Sperren von Konten.

## 3. Nicht-Ziele

- SAML direkt (läuft in der Praxis über einen Broker wie Keycloak oder Entra ID → OIDC).
- Mehrere Organisationen in einer Instanz.
- Feingranulare Rechte auf Feldebene.

## 4. Konzept

### 4.1 Identität

- Neues Feld `auth_source` an `app_users`: `LOCAL` oder `OIDC`. OIDC-Konten haben kein Passwort; `subject` + `issuer` identifizieren sie eindeutig.
- **Just-in-Time-Anlage:** Beim ersten OIDC-Login wird das Konto angelegt. Persona-Daten (Name, Farbe) kommen aus den Claims (`name`, `email`) bzw. werden generiert.
- **Persona bleibt die Domänen-Identität** (wie in Stufe 3 entschieden). Pro Konto gibt es weiter genau eine Persona; ihre Rolle ist jetzt der *Standard*, die tatsächliche Rolle kommt aus der Projektmitgliedschaft.
- Spring Security `oauth2Login` neben dem bestehenden Formular-Login; die Session-Mechanik (Spring Session JDBC, CSRF, `SpeclabPrincipal`) bleibt unverändert.
- **Lokaler Login abschaltbar:** `speclab.auth.local.enabled=false` in Produktion; ein einzelnes Break-Glass-Admin-Konto bleibt per Konfiguration erlaubt.
- Abmelden beendet die SpecLab-Session und leitet optional zum Logout des Identitätsanbieters (RP-Initiated Logout).

### 4.2 Projekte

Neues Modul `project` (Spring Modulith).

| Entität | Felder (Kern) |
|---|---|
| `project` | `id`, `key` (z. B. `PROJ`), `name`, `description`, `default_workflow_template`, `ai_policy_id` (→ Spec 2), `archived` |
| `project_membership` | `project_id`, `persona_id`, `roles` (Menge aus `RE`, `DEV`, `QA`, `PO`, `VIEWER`), `source` (`MANUAL`, `GROUP`) |
| `project_group_mapping` | `project_id`, `idp_group`, `roles` |

- `work_item` bekommt `project_id` (Pflicht). Migration: alle bestehenden Work Items landen in einem Projekt `DEFAULT`.
- Die Ticket-Naht (`TicketSystem`) wird pro Projekt konfiguriert (Jira-Projekt-Key bzw. Azure-DevOps-Projekt).
- Board, My Day, Inbox und Workflow-Board filtern nach Projekt; ein Projektwechsler sitzt im Header. „Alle meine Projekte“ bleibt als Sicht für My Day und Inbox.
- **`VIEWER`** ist eine neue Projektrolle für Lesende (z. B. Fachbereich, Management). Sie kann kommentieren (Spec 5), aber nicht freigeben.

### 4.3 Rechte

- **Organisationsrollen** (am Konto): `ORG_ADMIN` (heute `admin`), neu `PROJECT_CREATOR` (darf Projekte anlegen).
- **Projektrollen** (an der Mitgliedschaft): `PROJECT_ADMIN` zusätzlich zu den Domänenrollen; verwaltet Mitglieder, Gruppen-Mappings, Integrationen und KI-Richtlinie des Projekts.
- **Domänen-Gates** fragen künftig `membership.roles` statt `persona.role`. `ApprovalService` bleibt fail-closed: keine Mitgliedschaft → keine Freigabe.
- Prüfung zentral in einem `ProjectAccess`-Service im neuen Modul; Controller verwenden `@PreAuthorize("@projectAccess.can(#key, 'APPROVE')")` o. Ä.
- Zugriff auf ein fremdes Projekt liefert `404` (nicht `403`), damit Projektnamen nicht erratbar sind.

### 4.4 Gruppen-Mapping

- Gruppen kommen aus dem Claim `groups` (Entra ID: Gruppen-IDs oder App-Rollen; Keycloak: Gruppenpfade). Der Claim-Name ist konfigurierbar.
- Beim Login werden Mitgliedschaften mit `source=GROUP` neu berechnet. Manuelle Mitgliedschaften bleiben unberührt.
- Entra-ID-Overage (mehr als ~200 Gruppen im Token) wird erkannt; dann wird über Microsoft Graph nachgeladen oder der Admin auf App-Rollen verwiesen.

### 4.5 API-Tokens

- Tabelle `api_token`: `id`, `owner_account_id` oder `service_name`, `project_id` (optional), `scopes` (z. B. `spec:read`, `spec:write`, `workflow:approve` ist **nicht** vergebbar), `hash`, `expires_at`, `last_used_at`.
- Header `Authorization: Bearer slk_...`; nur der Hash wird gespeichert, das Token ist einmal sichtbar.
- **Freigaben sind nie per Token möglich**, nur durch einen angemeldeten Menschen (Leitprinzip „Mensch entscheidet“).
- Tokens sind die Grundlage für den MCP-Server (Spec 3) und CI-Rückmeldungen (Spec 4).

### 4.6 SCIM (Welle 3)

- SCIM-2.0-Endpunkte `/scim/v2/Users` und `/Groups` mit eigenem Bearer-Token.
- Deaktivieren über SCIM sperrt das Konto und beendet seine Sessions (bestehende `SessionRevocation`).

## 5. Oberfläche

- Login-Seite: Button „Mit Firmenkonto anmelden“; das Formular nur, wenn lokaler Login aktiv ist.
- Projektwechsler im Header; leere Zustände erklären „Du bist noch in keinem Projekt — wende dich an …“ mit Name des Projekt-Admins.
- Projekt-Einstellungen: Mitglieder, Gruppen-Mappings, Standard-Workflow, Ticket-Anbindung, KI-Richtlinie.
- Profil: eigene API-Tokens anlegen und widerrufen.

## 6. Akzeptanzkriterien

```gherkin
Szenario: Erstanmeldung über den Firmen-Login
  Angenommen OIDC ist mit Entra ID konfiguriert und die Gruppe "SL-PROJ-RE" ist auf Projekt PROJ mit Rolle RE gemappt
  Wenn sich eine Person aus dieser Gruppe erstmals anmeldet
  Dann wird ein Konto mit auth_source OIDC und eine Persona angelegt
  Und die Person ist Mitglied in PROJ mit der Rolle RE

Szenario: Freigabe nur mit Projektrolle
  Angenommen Paul ist in Projekt A "PO" und in Projekt B "VIEWER"
  Wenn Paul in Projekt B eine Freigabe abgibt
  Dann antwortet SpecLab mit 403 und es wird keine Entscheidung gespeichert

Szenario: Fremdes Projekt bleibt unsichtbar
  Angenommen Tom ist kein Mitglied von Projekt SECRET
  Wenn Tom /api/projects/SECRET/work-items aufruft
  Dann antwortet SpecLab mit 404

Szenario: Token kann nicht freigeben
  Angenommen ein API-Token mit Scope spec:write
  Wenn damit POST /api/features/{id}/workflow/approve aufgerufen wird
  Dann antwortet SpecLab mit 403

Szenario: Lokaler Login abgeschaltet
  Angenommen speclab.auth.local.enabled ist false
  Wenn POST /api/auth/login mit gültigen lokalen Zugangsdaten eines Nicht-Break-Glass-Kontos aufgerufen wird
  Dann antwortet SpecLab mit 401
```

## 7. Migration

- Flyway `V7__projects.sql`: Tabellen, Projekt `DEFAULT`, alle Work Items und Workflow-Instanzen dorthin, Mitgliedschaften aus der bisherigen `persona.role` für alle Personas.
- Demo-Profil: drei Demo-Projekte (z. B. „Kfz-Schaden“, „Vertragsportal“, „Plattform“) mit unterschiedlichen Mitgliedschaften, damit Projekttrennung vorführbar ist. Keycloak als optionaler Container im Compose-Profil `sso-demo`.

## 8. Risiken

- **Rollen-Umstellung berührt die Gates:** `ApprovalService`, Inbox und Verantwortlichkeiten lesen heute `persona.role`. Hoher Testaufwand; die bestehenden Spoof-Tests (`WorkflowApprovalSpoofTest`) müssen um Projektgrenzen erweitert werden.
- **Gruppen-Claims sind je Anbieter verschieden.** Für Entra ID und Keycloak je ein dokumentiertes Beispiel-Setup.
- **Datenmodell:** `project_id` an `work_item` ist der einzige harte Bruch. Alle anderen Tabellen hängen über das Work Item am Projekt.

## 9. Offene Fragen

- Darf eine Person mehrere Domänenrollen im selben Projekt haben (z. B. RE und QA in kleinen Teams)? Vorschlag: ja, aber nicht zwei Freigaben desselben Gates durch dieselbe Person (Vier-Augen, siehe Spec 5).
- Sollen Projekte aus Jira- bzw. Azure-DevOps-Projekten automatisch angelegt werden können?
