-- Eigene Spaltennamen je Projekt für die sechs Board-Phasen. Die Phase selbst (Gates, Jira-Mapping) bleibt fest.
CREATE TABLE stage_label (
    id         uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES project(id),
    stage      varchar(32) NOT NULL CHECK (stage IN ('DRAFT', 'APPROVAL', 'IMPLEMENTATION', 'DEV_TEST', 'STAGING', 'PRODUCTION')),
    label      varchar(40) NOT NULL CHECK (length(btrim(label)) > 0),
    UNIQUE (project_id, stage)
);
