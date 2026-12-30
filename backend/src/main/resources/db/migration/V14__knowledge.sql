-- Wissensbasis: projektbezogene Quellen (Text oder hochgeladene .md/.txt), die KI-Funktionen als Kontext nutzen
CREATE TABLE knowledge_source (
  id          uuid PRIMARY KEY,
  project_id  uuid         NOT NULL REFERENCES project(id),
  title       varchar(200) NOT NULL,
  kind        varchar(16)  NOT NULL,
  file_name   varchar(255),
  content     text         NOT NULL,
  size_chars  integer      NOT NULL,
  created_by  varchar(32)  NOT NULL REFERENCES persona(id),
  created_at  timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_knowledge_source_project ON knowledge_source(project_id, created_at);
