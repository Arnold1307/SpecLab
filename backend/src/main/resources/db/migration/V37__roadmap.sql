-- Roadmap: Meilensteine je Projekt mit Zieltermin. Ein Ticket gehört höchstens zu einem Meilenstein.
CREATE TABLE milestone (
    id          uuid PRIMARY KEY,
    project_id  uuid NOT NULL REFERENCES project(id),
    name        varchar(120) NOT NULL,
    description varchar(1000),
    target_on   date NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX milestone_project_idx ON milestone (project_id, target_on);

CREATE TABLE milestone_item (
    work_item_id uuid PRIMARY KEY REFERENCES work_item(id),
    milestone_id uuid NOT NULL REFERENCES milestone(id) ON DELETE CASCADE,
    assigned_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX milestone_item_milestone_idx ON milestone_item (milestone_id);
