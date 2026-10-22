# Projekt-Repo-Anbindung – Design

Stand: 2026-10-18 · Status: umgesetzt (als KI-SDLC Welle 2; Plan vollständig abgearbeitet, Rückfluss seit `cfe5902` in `main`)

## Intention

„Frag den Code“ beantwortet Fragen heute aus einer fest codierten Demo-Datenbasis. Damit die Funktion echten Code durchsucht, muss jedes Projekt wissen, in welchem Repo sein Code liegt. Deshalb wird beim Anlegen eines Projekts ein Repo verknüpft. Die Zugangsdaten zum Git-Host pflegen Admins in den Einstellungen, nicht pro Projekt.

## Ziele

- Beim Anlegen eines Projekts ist die Repo-Angabe Pflicht: GitLab-Projektpfad (z. B. `gruppe/app`) und Standard-Branch.
- Die Verbindung zum GitLab-Server (Basis-URL und Zugriffstoken) wird unter den Einstellungen gepflegt. Das Token wird verschlüsselt gespeichert, wie bei `ai.api-key` und `jira.api-token`.
- „Frag den Code“ sucht im Repo des Projekts über die GitLab-API und liefert Quellverweise mit Pfad und Zeilennummer.
- Die Verknüpfung ist im Projekt sichtbar und änderbar (Projekt-Einstellungen, nur Projekt-Admin).

## Nicht-Ziele (Version 1)

- Kein Klonen des Repos und kein eigener Index. Die Suche läuft über die GitLab-API.
- Kein GitHub, Bitbucket oder anderer Host. Nur GitLab.
- Keine Mehrfach-Repos pro Projekt.
- Keine Änderung am Merge-Request-Ablauf (`openMergeRequest`, `merge`). Er bleibt beim bestehenden Adapter.

## Anti-Ziele

- Das Zugriffstoken darf nie im Browser, in API-Antworten oder im Log erscheinen.
- Ein Projekt darf nie Code eines anderen Repos durchsuchen. Die Suche nutzt ausschließlich das Repo des Projekts.
- Ein Repo-Pfad darf nicht eingegeben werden, der nicht existiert oder auf den das Token keinen Zugriff hat. Die Prüfung läuft beim Speichern.

## Constraints

- Spring Modulith: Das Modul `project` darf nicht direkt auf `integration` zugreifen. Die Suche läuft über eine Schnittstelle, die `project` oder `workshop` aufruft.
- Einstellungen sind admin-only (Pfadregel `/api/admin/**`).
- Flyway: neue Migrationen ab `V14`. `V13` ist bereits doppelt belegt (`V13__app_settings.sql` und `V13__knowledge.sql`), das muss vor dem Merge geklärt werden.
- Profil `demo` bleibt bei `DemoRepoAdapter` für die Suche, damit die Demo offline funktioniert.

## Entscheidungen

Entscheidungen, die ich getroffen habe (bitte prüfen):

1. **Host:** GitLab, bestätigt durch dich. Der Demo-Adapter verweist bereits auf `gitlab.acme.internal`.
2. **Ablage der Zugangsdaten:** Einstellungen `repo.base-url` (Klartext) und `repo.token` (Secret). Beide in `SettingsController.KNOWN` eintragen.
3. **Ablage der Verknüpfung:** Neue Spalten an `project`: `repo_path varchar(255)` und `repo_default_branch varchar(128) default 'main'`. Migration `V14__project_repo.sql`.
4. **Pflicht bei Neuanlage:** `ProjectService.createProject` und `CreateProjectRequest` bekommen `repoPath` als Pflichtfeld. Der Branch fällt auf `main` zurück, wenn er leer ist.
5. **Bestehende Projekte:** Ohne Repo bleiben sie nutzbar. Die Spalte ist nullable. „Frag den Code“ zeigt dann den Hinweis „Kein Repo verknüpft“. Nachträglich verknüpfen geht über die Projekt-Einstellungen.
6. **Prüfung:** Beim Speichern des Repo-Pfads ruft der Server `GET /api/v4/projects/:urlencoded-path` mit dem Token auf. Bei Fehler wird das Speichern abgelehnt.
7. **Suche:** `GET /api/v4/projects/:id/search?scope=blobs&search=<frage>`. Die Treffer liefern `path`, `startline` und `data`. Daraus entstehen die Quellen (`Pfad:Lnn`) für den Prompt.
8. **Port:** Neue Schnittstelle `CodeSearch` im Modul `integration` mit `Map<String,String> search(String repoPath, String branch, String query)`. Der Adapter `GitLabCodeSearch` implementiert sie. Der Demo-Adapter bekommt die Implementierung für das Profil `demo`.
9. **Seed-Daten:** In `db/demo` bekommt das Demo-Projekt den Pfad `proj/app`, passend zum Demo-Adapter.
10. **Frontend:** Formular „Neues Projekt“ bekommt ein Pflichtfeld „Repo (GitLab-Pfad)“ mit Feldvalidierung. Die Projektansicht zeigt den verknüpften Pfad.

## Zu klären (für den Bauplan)

- Ob der Ask-Pfad heute vom Spec zum Projekt kommt (`AskTheCodeService` bekommt `specVersionId`, nicht `projectId`). Der Weg Spec → WorkItem → Projekt muss im Code geprüft werden.
- Ob der Branch im Ask-Pfad benötigt wird. Standard ist der Default-Branch des Projekts.

## Abnahme

- Neues Projekt ohne Repo-Pfad wird mit 400 abgelehnt.
- Neues Projekt mit nicht existierendem Repo-Pfad wird abgelehnt (Prüfung gegen GitLab).
- Token erscheint nach dem Speichern nur als „gesetzt“ in `GET /api/admin/settings`.
- „Frag den Code“ im Profil `demo` liefert wie bisher die Demo-Antwort.
- „Frag den Code“ im Profil mit GitLab liefert Treffer aus dem Repo des Projekts.
- Projekt ohne Repo: Frag den Code zeigt den Hinweis statt einer Suche.
