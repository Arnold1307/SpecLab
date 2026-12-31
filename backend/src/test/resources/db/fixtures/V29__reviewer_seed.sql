-- Testdaten fuer Q-1: Reviewer-Persona "rita" (Rolle REVIEWER). Liegt bewusst nach V28
-- (CHECK-Constraint mit REVIEWER); V2__seed.sql laeuft davor und kann REVIEWER nicht speichern.
-- Standardprojekt wie in V9: Mitgliedschaft mit Projektrolle REVIEWER plus VIEWER.
INSERT INTO persona(id, name, role, avatar_color) VALUES
 ('rita','Rita','REVIEWER','#7c3aed');

INSERT INTO project_membership (id, project_id, persona_id, roles, source, created_at)
VALUES (gen_random_uuid(), '00000000-0000-0000-0000-000000000001', 'rita', 'REVIEWER,VIEWER', 'MANUAL', now())
ON CONFLICT (project_id, persona_id) DO NOTHING;
