-- Stufe 4 Welle 1: Projekte, Mitgliedschaften und Gruppen-Mappings
CREATE TABLE project (
  id                        uuid PRIMARY KEY,
  key                       varchar(32)  NOT NULL UNIQUE,
  name                      varchar(128) NOT NULL,
  description               text,
  default_workflow_template varchar(64)  NOT NULL DEFAULT 'standard-approval',
  archived                  boolean      NOT NULL DEFAULT false,
  created_at                timestamptz  NOT NULL DEFAULT now(),
  updated_at                timestamptz  NOT NULL DEFAULT now()
);

-- Initiales Standardprojekt für bestehende Einträge
INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'DEFAULT', 'Standardprojekt', 'Standardprojekt für bestehende Einträge', 'standard-approval', false, now(), now());

-- WorkItem mit Projekt verknüpfen
ALTER TABLE work_item ADD COLUMN project_id uuid REFERENCES project(id);
UPDATE work_item SET project_id = '00000000-0000-0000-0000-000000000001';
ALTER TABLE work_item ALTER COLUMN project_id SET NOT NULL;
CREATE INDEX idx_work_item_project ON work_item(project_id);

-- Projektmitgliedschaften
CREATE TABLE project_membership (
  id         uuid PRIMARY KEY,
  project_id uuid NOT NULL REFERENCES project(id),
  persona_id varchar(32) NOT NULL REFERENCES persona(id),
  roles      varchar(255) NOT NULL,
  source     varchar(32) NOT NULL DEFAULT 'MANUAL',
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_project_membership UNIQUE (project_id, persona_id)
);
CREATE INDEX idx_project_membership_persona ON project_membership(persona_id);

-- Bestehende Personas mit ihren Rollen in das Standardprojekt aufnehmen
INSERT INTO project_membership (id, project_id, persona_id, roles, source, created_at)
SELECT gen_random_uuid(), '00000000-0000-0000-0000-000000000001', id,
       CASE
         WHEN id = 'admin' THEN 'PROJECT_ADMIN,RE,DEV,QA,PO,VIEWER'
         ELSE role || ',VIEWER'
       END,
       'MANUAL', now()
FROM persona
ON CONFLICT (project_id, persona_id) DO NOTHING;

-- Gruppen-Mapping für Identity-Provider (OIDC)
CREATE TABLE project_group_mapping (
  id         uuid PRIMARY KEY,
  project_id uuid NOT NULL REFERENCES project(id),
  idp_group  varchar(128) NOT NULL,
  roles      varchar(255) NOT NULL,
  CONSTRAINT uq_project_group_mapping UNIQUE (project_id, idp_group)
);
