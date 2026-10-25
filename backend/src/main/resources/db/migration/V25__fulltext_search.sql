-- Full-text indexes for the project search (GET /api/projects/{id}/search).
-- Only content that may be read as project knowledge is indexed: accepted knowledge sources and approved spec versions.
-- The expressions must match the search query exactly, otherwise PostgreSQL cannot use the index.
CREATE INDEX ix_knowledge_source_fts ON knowledge_source
    USING gin (to_tsvector('german', title || ' ' || content))
    WHERE status = 'ACCEPTED';

CREATE INDEX ix_spec_version_fts ON spec_version
    USING gin (to_tsvector('german', why || ' ' || what || ' ' || design_md))
    WHERE status = 'APPROVED';
