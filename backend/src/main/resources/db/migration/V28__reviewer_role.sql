-- Q-1 (Entscheidung 13.11.2026): neue Rolle REVIEWER. Gate 1 (Spec-Freigabe) wird von einem
-- Reviewer und einem PO freigegeben (WORKFLOW.md). Die CHECK-Constraints der Rollenspalten
-- werden um REVIEWER erweitert; die bestehenden Werte bleiben erhalten.

ALTER TABLE persona DROP CONSTRAINT IF EXISTS persona_role_check;
ALTER TABLE persona ADD CONSTRAINT persona_role_check
    CHECK (role IN ('RE','BA','DEV','QA','PO','REVIEWER'));

ALTER TABLE gate1_approval DROP CONSTRAINT IF EXISTS gate1_approval_role_check;
ALTER TABLE gate1_approval ADD CONSTRAINT gate1_approval_role_check
    CHECK (role IN ('RE','DEV','QA','PO','REVIEWER'));
