# Settings-Menü (KI, Jira, Git) Implementation Plan

> **For agentic workers:** Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Admins can view and edit the AI, Jira and (phase 2) Git connections in the app: base URL, API key, model. Changes take effect without restart.

**Architecture:** A new Spring Modulith module `settings` stores connection settings in table `app_settings`. Secret values are encrypted with AES-GCM; the master key comes from `SPECLAB_SECRET_KEY`. Stored values override the environment defaults. The AI gateway is rebuilt when AI settings change. Access is admin-only.

**Tech Stack:** Spring Boot 4.1.1, Spring AI (AnthropicChatOptions with apiKey/baseUrl), Flyway, JUnit 5, React + TanStack Query.

**Spec:** conversation decisions, 2026-10-18: (A) secrets encrypted in DB, (A) changes apply immediately, admin-only editing. Git provider deferred to phase 2.

## Global Constraints

- Secrets are never returned by the API in clear text; the API only reports "gesetzt" or "nicht gesetzt".
- Secrets are never logged, and never appear in exception messages.
- `SPECLAB_SECRET_KEY` is required when any secret is stored; without it the settings page is read-only and says so.
- Only ADMIN accounts may read or write settings (`/api/admin/settings/**`).
- Module boundaries: other modules use only the `settings` API package.

## Review Focus

1. Changing the master key makes stored secrets unreadable; the UI must say so instead of failing silently.
2. A rejected key in the settings must not leave the AI gateway half-switched (old and new mixed).
3. Test connection must not echo the key back, even in error messages.
4. Clearing a field must delete the stored override and fall back to the environment, not store an empty string.

## Phase 1 tasks

### Task 1: Settings storage and encryption
- Migration `V9__app_settings.sql`: `app_settings(key varchar(64) primary key, value text, secret boolean not null default false, updated_at timestamptz not null)`.
- `SecretCipher` (AES-GCM, random 12-byte IV per write, key from `SPECLAB_SECRET_KEY`, 32 bytes base64).
- Tests: round trip; tampered ciphertext fails; missing key makes write fail with a readable message, read of a non-secret still works.

### Task 2: Settings service and admin API
- `SettingsService.get(key)`, `set(key, value, secret)`, `clear(key)`; `GET /api/admin/settings` returns masked view.
- Tests: non-admin gets 401/403; secret value absent from every response and from the audit/log; clear falls back to environment.

### Task 3: AI gateway reconfiguration
- `AiConfig` builds the gateway through a holder that can be rebuilt; a settings change rebuilds it atomically (build new gateway first, swap only on success).
- Tests: change model → next call uses new model; invalid base URL keeps the old gateway.

### Task 4: Jira settings
- Jira base URL, email, API token, project key move into `SettingsService` with environment as fallback.
- Risk: the TicketSystem bean is conditional at startup. Phase 1 decision: Jira on/off stays at startup; URL, email, token, project key change at runtime (JiraClient rebuilt).

### Task 5: Frontend settings page
- Route `/settings` (admin only), sidebar entry, form per connection, masked secret field with "ändern" action, "Verbindung testen" button per connection.
- Tests: form renders masked state, saving sends only changed fields, non-admin does not see the menu.

## Phase 2 (after your answer)
- Git provider (GitHub or GitLab, possibly both): URL, token, default repository; same pattern as Jira.

## Open questions
- Which Git provider first?
- Should the existing `SPECLAB_*` environment variables stay supported after the UI exists? Plan assumes yes, as fallback.
