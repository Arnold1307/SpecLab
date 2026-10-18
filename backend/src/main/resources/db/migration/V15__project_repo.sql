-- Projekt-Repo-Anbindung: Pfad und Standard-Branch im GitLab (NULL = Projekt ohne Repo, z. B. das Standardprojekt)
ALTER TABLE project ADD COLUMN repo_path varchar(255);
ALTER TABLE project ADD COLUMN repo_default_branch varchar(128);
