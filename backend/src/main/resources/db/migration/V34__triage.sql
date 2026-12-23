-- Posteingang (Triage): neu eingegangene Tickets, bevor sie ins Team-Board übernommen werden.
CREATE TABLE triage_item (
    work_item_id uuid PRIMARY KEY REFERENCES work_item(id),
    state        varchar(16) NOT NULL CHECK (state IN ('OPEN', 'ACCEPTED', 'DECLINED', 'DUPLICATE')),
    reason       varchar(300),
    duplicate_of varchar(64),
    created_at   timestamptz NOT NULL DEFAULT now(),
    decided_at   timestamptz,
    decided_by   varchar(100)
);
CREATE INDEX triage_item_state_idx ON triage_item (state);
