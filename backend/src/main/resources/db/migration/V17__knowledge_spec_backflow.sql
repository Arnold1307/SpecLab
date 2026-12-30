-- Rückfluss: gemergte Specs werden nach dem Release als Wissensquelle übernommen (Art SPEC).
ALTER TABLE knowledge_source ADD COLUMN origin_work_item_id uuid;
ALTER TABLE knowledge_source ADD COLUMN origin_spec_version_id uuid;
ALTER TABLE knowledge_source ADD COLUMN origin_release_id uuid;
ALTER TABLE knowledge_source ADD COLUMN origin_merge_request varchar(1000);
ALTER TABLE knowledge_source ADD COLUMN origin_commit_sha varchar(64);
-- Ein Release wird höchstens einmal übernommen, auch bei doppelt zugestellten Events.
CREATE UNIQUE INDEX uq_knowledge_source_release ON knowledge_source(origin_release_id) WHERE origin_release_id IS NOT NULL;
-- Automatische Einträge werden vom System (created_by = 'system') angelegt, nicht von einer Persona.
ALTER TABLE knowledge_source DROP CONSTRAINT IF EXISTS knowledge_source_created_by_fkey;
