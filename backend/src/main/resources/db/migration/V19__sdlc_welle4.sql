-- SDLC Welle 4: Quellen je Anforderung, Annahmen je Spec-Version, empfohlene Antwort je Grill-Frage
ALTER TABLE requirement ADD COLUMN sources jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE spec_version ADD COLUMN assumptions jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE workshop_message ADD COLUMN recommended_answer varchar(2000);
