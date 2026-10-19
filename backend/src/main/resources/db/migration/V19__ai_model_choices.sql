CREATE TABLE ai_model_choice (
    persona_id varchar(100) NOT NULL,
    purpose varchar(50) NOT NULL,
    provider varchar(100) NOT NULL,
    model varchar(255) NOT NULL,
    PRIMARY KEY (persona_id, purpose)
);
ALTER TABLE workshop_message ADD COLUMN recommended_answer text;
ALTER TABLE workshop_message ADD COLUMN model_provider varchar(100);
ALTER TABLE workshop_message ADD COLUMN model_name varchar(255);

CREATE TABLE ai_model_catalog (id integer PRIMARY KEY CHECK (id = 1), configuration text NOT NULL);
