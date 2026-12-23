-- Teilaufgaben: ein Ticket kann einem Eltern-Ticket im selben Projekt untergeordnet sein.
CREATE TABLE sub_issue (
    work_item_id uuid PRIMARY KEY REFERENCES work_item(id),
    parent_id    uuid NOT NULL REFERENCES work_item(id),
    created_at   timestamptz NOT NULL DEFAULT now(),
    CHECK (work_item_id <> parent_id)
);
CREATE INDEX sub_issue_parent_idx ON sub_issue (parent_id);
