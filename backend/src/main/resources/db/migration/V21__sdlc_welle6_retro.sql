-- SDLC Welle 6: Spec-Retro. Retro-Läufe mit Notizen und Befunden; Vorschläge laufen über die Wissensbasis.
CREATE TABLE retro (
    id             uuid PRIMARY KEY,
    work_item_id   uuid         NOT NULL REFERENCES work_item(id),
    project_id     uuid         NOT NULL,
    started_by     varchar(32)  NOT NULL REFERENCES persona(id),
    created_at     timestamptz  NOT NULL,
    model_provider varchar(64),
    model_name     varchar(128)
);
CREATE INDEX idx_retro_work_item ON retro(work_item_id, created_at DESC);

CREATE TABLE retro_note (
    id       uuid PRIMARY KEY,
    retro_id uuid NOT NULL REFERENCES retro(id) ON DELETE CASCADE,
    seq      int  NOT NULL,
    text     text NOT NULL,
    source   varchar(500)
);
CREATE INDEX idx_retro_note_retro ON retro_note(retro_id, seq);

-- knowledge_id ohne Fremdschlüssel: Ablehnung eines Vorschlags löscht den Wissenseintrag.
CREATE TABLE retro_finding (
    id              uuid PRIMARY KEY,
    retro_id        uuid    NOT NULL REFERENCES retro(id) ON DELETE CASCADE,
    seq             int     NOT NULL,
    text            text    NOT NULL,
    refs            jsonb   NOT NULL,
    proposal_kind   varchar(16),
    proposal_title  varchar(200),
    proposal_text   text,
    knowledge_id    uuid,
    proposal_reused boolean NOT NULL DEFAULT false
);
CREATE INDEX idx_retro_finding_retro ON retro_finding(retro_id, seq);

ALTER TABLE knowledge_source ADD COLUMN origin_retro_id uuid;
