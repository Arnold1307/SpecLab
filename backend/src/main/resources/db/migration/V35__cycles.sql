-- Zyklen (Sprints) je Projekt. Offene Tickets wandern beim Abschluss in den nächsten geplanten Zyklus.
CREATE TABLE cycle (
    id          uuid PRIMARY KEY,
    project_id  uuid NOT NULL REFERENCES project(id),
    name        varchar(120) NOT NULL,
    starts_on   date NOT NULL,
    ends_on     date NOT NULL,
    state       varchar(16) NOT NULL CHECK (state IN ('PLANNED', 'ACTIVE', 'CLOSED')),
    closed_at   timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now(),
    CHECK (ends_on > starts_on)
);
CREATE UNIQUE INDEX cycle_one_active_per_project ON cycle (project_id) WHERE state = 'ACTIVE';
CREATE INDEX cycle_project_idx ON cycle (project_id, starts_on);

CREATE TABLE cycle_assignment (
    work_item_id uuid PRIMARY KEY REFERENCES work_item(id),
    cycle_id     uuid NOT NULL REFERENCES cycle(id) ON DELETE CASCADE,
    assigned_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX cycle_assignment_cycle_idx ON cycle_assignment (cycle_id);
