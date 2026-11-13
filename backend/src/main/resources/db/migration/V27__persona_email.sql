-- Projektmitglieder per Name und E-Mail: E-Mail identifiziert eine Persona eindeutig (case-insensitive)
ALTER TABLE persona ADD COLUMN email varchar(254);
CREATE UNIQUE INDEX uq_persona_email ON persona (lower(email)) WHERE email IS NOT NULL;
