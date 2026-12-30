CREATE TABLE lodestar_idea_inbox (
    event_id       uuid PRIMARY KEY,
    event_type     varchar(32) NOT NULL,
    idea_ref       varchar(50) NOT NULL UNIQUE,
    status         varchar(16) NOT NULL CHECK (status IN ('PROCESSING', 'ACCEPTED', 'IGNORED')),
    work_item_id   uuid UNIQUE REFERENCES work_item(id),
    spec_version_id uuid UNIQUE REFERENCES spec_version(id),
    received_at    timestamptz NOT NULL DEFAULT now(),
    CHECK (
        (status IN ('PROCESSING', 'IGNORED') AND work_item_id IS NULL AND spec_version_id IS NULL)
        OR
        (status = 'ACCEPTED' AND work_item_id IS NOT NULL AND spec_version_id IS NOT NULL)
    )
);
