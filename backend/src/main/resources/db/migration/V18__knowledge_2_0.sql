-- Wissensbasis 2.0: Status (ACCEPTED vs PROPOSED) fuer Vorschlaege aus KI/Werkstatt/Retro
ALTER TABLE knowledge_source ADD COLUMN status varchar(16) NOT NULL DEFAULT 'ACCEPTED';
CREATE INDEX idx_knowledge_source_project_status ON knowledge_source(project_id, status);

-- Rolle BA (Business Analyst) mit RE-Rechten ergaenzen
ALTER TABLE persona DROP CONSTRAINT IF EXISTS persona_role_check;
ALTER TABLE persona ADD CONSTRAINT persona_role_check CHECK (role IN ('RE','BA','DEV','QA','PO'));
