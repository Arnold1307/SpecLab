# Screenshots der Anwendung (Demo-Daten)

Aufgenommen am 2026-12-23 im Docker-Stack mit dem Profil `golden-path` und `SPECLAB_WORKFLOW_AUTO_APPROVE=true` (synthetische Demo-Konten, keine echten Daten).

- Anmeldung für die meisten Seiten: `tom` (DEV), Passwort `golden-path-demo`.
- Admin-Seiten (`21`–`24`) und Compliance (`12`): Konto `admin` (Admin, Rolle RE).
- Die Work-Item-Seiten zeigen `PROJ-385` mit freigegebener Spec. Tickets, Specs, Freigaben, Zyklus und Meilenstein wurden über die API angelegt; `scripts/demo-data.sh` erzeugt andere, kürzere Beispiele. Die KI-Antworten sind vorbereitete Texte des Profils, kein echter Modellaufruf.

| Datei | Route | Ansicht |
|---|---|---|
| `00-login.png` | `/` (abgemeldet) | Anmeldung |
| `01-startseite-mein-tag.png` | `/` | Mein Tag (Startseite nach Anmeldung) |
| `02-neues-feature.png` | `/neu/feature` | Neues Feature anlegen |
| `03-board.png` | `/board` | Board |
| `04-workflow-board.png` | `/workflows/board` | Workflow-Board (auch Freigaben) |
| `05-work-item-uebersicht.png` | `/items/PROJ-385` | Work Item, Übersicht |
| `06-work-item-werkstatt.png` | `/items/PROJ-385/werkstatt` | Werkstatt |
| `07-work-item-spec.png` | `/items/PROJ-385/spec` | Spezifikation |
| `08-work-item-freigabe.png` | `/items/PROJ-385/freigabe` | Freigabe (Review) |
| `09-work-item-abnahme.png` | `/items/PROJ-385/abnahme` | Abnahme |
| `10-work-item-release.png` | `/items/PROJ-385/release` | Release |
| `11-work-item-retro.png` | `/items/PROJ-385/retro` | Retro |
| `12-work-item-compliance.png` | `/items/PROJ-385/compliance` | Compliance-Trace |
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
| `26-archiv.png` | `/archiv` | Archiv |
| `27-trends-platzhalter.png` | `/trends` | Trends (noch Platzhalter) |
| `28-neues-incident-platzhalter.png` | `/neu/incident` | Neues Incident (noch Platzhalter) |
| `29-posteingang.png` | `/posteingang` | Posteingang |
| `30-zyklen.png` | `/zyklen` | Zyklen |
| `31-roadmap.png` | `/roadmap` | Roadmap |

Die Seiten `/trends` und `/neu/incident` sind im Router als Platzhalter (`comingSoon`) hinterlegt.

Hinweis zur Rechteprüfung: Als `tom` (DEV) zeigt die Admin-Seite „Keine Berechtigung“. Die Admin-Screenshots stammen deshalb von `admin`.
