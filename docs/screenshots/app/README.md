# Screenshots der Anwendung (Demo-Daten)

Aufgenommen am 2026-12-20 mit dem Profil `golden-path` (synthetische Demo-Konten, keine echten Daten) und dem Vite-Dev-Server auf `http://localhost:5173`.

- Anmeldung für die meisten Seiten: `tom` (DEV), Passwort `golden-path-demo`.
- Admin-Seiten (`21`–`24`): Konto `admin` (Admin, Rolle RE).
- Stand 2026-12-23: `07-work-item-spec.png` neu aufgenommen, nach Klick auf „Paket erzeugen“ im Abschnitt „Übergabepaket für externe Werkzeuge (factory-spec/v1)“. Zu sehen ist der Hinweis „Für den Release-Nachweis“ mit dem `Spec-Ref`-Zeilenvorschlag und dem Hinweis auf die fehlende Personen-Freigabe. Die übrigen Screenshots sind unverändert vom 2026-12-20.

Die Work-Item-Seiten zeigen `PROJ-387`. Die Demo-Daten stammten zum Aufnahmezeitpunkt aus einer manuell angelegten Datenbank; `scripts/demo-data.sh` erzeugt dieselben Titel in anderer Reihenfolge der Schlüssel.

| Datei | Route | Ansicht |
|---|---|---|
| `00-login.png` | `/` (abgemeldet) | Anmeldung |
| `01-startseite-mein-tag.png` | `/` | Mein Tag (Startseite nach Anmeldung) |
| `02-neues-feature.png` | `/neu/feature` | Neues Feature anlegen |
| `03-board.png` | `/board` | Board |
| `04-workflow-board.png` | `/workflows/board` | Workflow-Board (auch Freigaben) |
| `05-work-item-uebersicht.png` | `/items/PROJ-387` | Work Item, Übersicht |
| `06-work-item-werkstatt.png` | `/items/PROJ-387/werkstatt` | Werkstatt |
| `07-work-item-spec.png` | `/items/PROJ-387/spec` | Spezifikation |
| `08-work-item-freigabe.png` | `/items/PROJ-387/freigabe` | Freigabe (Review) |
| `09-work-item-abnahme.png` | `/items/PROJ-387/abnahme` | Abnahme |
| `10-work-item-release.png` | `/items/PROJ-387/release` | Release |
| `11-work-item-retro.png` | `/items/PROJ-387/retro` | Retro |
| `12-work-item-compliance.png` | `/items/PROJ-387/compliance` | Compliance-Trace |
| `13-freigaben.png` | `/freigaben` | Freigaben |
| `14-abnahmen.png` | `/abnahmen` | Abnahmen |
| `15-wissen.png` | `/wissen` | Wissensbasis |
| `16-suche.png` | `/suche` | Suche |
| `17-projekte.png` | `/projects` | Projekte |
| `18-tokens.png` | `/tokens` | API-Tokens |
| `19-code-fragen.png` | `/code` | Fragen an den Code (`/ask`) |
| `20-versionen.png` | `/versionen` | Versionen |
| `21-audit-log.png` | `/audit` | Audit-Log (Admin) |
| `22-admin-benutzer.png` | `/admin/users` | Konten (Admin) |
| `23-admin-webhooks.png` | `/admin/webhooks` | Webhooks (Admin) |
| `24-admin-einstellungen.png` | `/admin/settings` | Einstellungen (Admin) |
| `25-neues-work-item.png` | `/items/new` | Neues Work Item |
| `26-archiv-platzhalter.png` | `/archiv` | Archiv (noch Platzhalter) |
| `27-trends-platzhalter.png` | `/trends` | Trends (noch Platzhalter) |
| `28-neues-incident-platzhalter.png` | `/neu/incident` | Neues Incident (noch Platzhalter) |

Die Seiten `/archiv`, `/trends` und `/neu/incident` sind im Router als Platzhalter (`comingSoon`) hinterlegt.

Hinweis zur Rechteprüfung: Als `tom` (DEV) zeigt die Admin-Seite „Keine Berechtigung“. Die Admin-Screenshots stammen deshalb von `admin`.
