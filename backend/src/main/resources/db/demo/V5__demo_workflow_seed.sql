-- V5: Seed default workflow templates, demo workflow instances, approvals, and events

-- 1. Built-in Workflow Templates
INSERT INTO workflow_templates (id, template_key, name, version, definition, created_at, updated_at) VALUES
('b1000000-0000-0000-0000-000000000001', 'standard-approval', 'Standard Approval', '1.0', '{
  "id": "standard-approval",
  "name": "Standard Approval",
  "version": "1.0",
  "description": "Brainstorm -> Grill -> Proposal -> Approval -> Deploy",
  "stages": [
    {
      "id": "draft",
      "name": "Brainstorm & Grill",
      "description": "Feature is being researched and clarified",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["SpecSubmitted"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "proposal",
      "name": "Proposal Review",
      "description": "Technical and product review of the proposal",
      "approvers": ["role:lead-engineer", "role:product-owner"],
      "requiredApprovals": 2,
      "autoTransitionOn": [],
      "timeout": 172800,
      "timeoutUnit": "seconds",
      "notifications": ["email", "in-app"],
      "escalateAfterTimeout": true,
      "escalateTo": ["role:manager"],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "approved",
      "name": "Approved for Deployment",
      "description": "Accepted and ready for deployment",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["ApprovedByAll"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "deploy",
      "name": "Deployment",
      "description": "Deployment to production",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["DeploymentTriggered"],
      "timeout": null,
      "notifications": ["email"],
      "syncJiraStatus": "Done"
    }
  ]
}'::jsonb, now() - interval '30 days', now() - interval '30 days')
ON CONFLICT (template_key) DO NOTHING;

INSERT INTO workflow_templates (id, template_key, name, version, definition, created_at, updated_at) VALUES
('b1000000-0000-0000-0000-000000000002', 'fast-track', 'Fast-Track Approval', '1.0', '{
  "id": "fast-track",
  "name": "Fast-Track Approval",
  "version": "1.0",
  "description": "Low-risk improvements with 1 approver, 24h timeout",
  "stages": [
    {
      "id": "draft",
      "name": "Brainstorm & Grill",
      "description": "Quick refinement",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["SpecSubmitted"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "proposal",
      "name": "Peer Review",
      "description": "Single peer review required",
      "approvers": ["role:lead-engineer"],
      "requiredApprovals": 1,
      "autoTransitionOn": [],
      "timeout": 86400,
      "timeoutUnit": "seconds",
      "notifications": ["email", "in-app"],
      "escalateAfterTimeout": false,
      "escalateTo": [],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "approved",
      "name": "Approved",
      "description": "Ready for deploy",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["ApprovedByAll"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "deploy",
      "name": "Deployment",
      "description": "Deploy changes",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["DeploymentTriggered"],
      "timeout": null,
      "notifications": ["email"],
      "syncJiraStatus": "Done"
    }
  ]
}'::jsonb, now() - interval '30 days', now() - interval '30 days')
ON CONFLICT (template_key) DO NOTHING;

INSERT INTO workflow_templates (id, template_key, name, version, definition, created_at, updated_at) VALUES
('b1000000-0000-0000-0000-000000000003', 'security-review', 'Security-Critical Approval', '1.0', '{
  "id": "security-review",
  "name": "Security-Critical Approval",
  "version": "1.0",
  "description": "Two review stages: standard proposal + mandatory security approval gate",
  "stages": [
    {
      "id": "draft",
      "name": "Brainstorm & Grill",
      "description": "Security-focused refinement",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["SpecSubmitted"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "proposal",
      "name": "Proposal Review",
      "description": "Technical and product review",
      "approvers": ["role:lead-engineer", "role:product-owner"],
      "requiredApprovals": 2,
      "autoTransitionOn": [],
      "timeout": 172800,
      "timeoutUnit": "seconds",
      "notifications": ["email", "in-app"],
      "escalateAfterTimeout": true,
      "escalateTo": ["role:manager"],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "security-review",
      "name": "Security Assessment",
      "description": "Security team gate for auth, data protection, and compliance",
      "approvers": ["role:security-lead", "role:lead-engineer"],
      "requiredApprovals": 1,
      "autoTransitionOn": [],
      "timeout": 259200,
      "timeoutUnit": "seconds",
      "notifications": ["email", "in-app"],
      "escalateAfterTimeout": true,
      "escalateTo": ["role:manager"],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "approved",
      "name": "Approved for Deployment",
      "description": "Accepted and ready for deployment",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["ApprovedByAll"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "deploy",
      "name": "Deployment",
      "description": "Deployment to production",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["DeploymentTriggered"],
      "timeout": null,
      "notifications": ["email"],
      "syncJiraStatus": "Done"
    }
  ]
}'::jsonb, now() - interval '30 days', now() - interval '30 days')
ON CONFLICT (template_key) DO NOTHING;

INSERT INTO workflow_templates (id, template_key, name, version, definition, created_at, updated_at) VALUES
('b1000000-0000-0000-0000-000000000004', 'urgent-hotfix', 'Urgent Hotfix', '1.0', '{
  "id": "urgent-hotfix",
  "name": "Urgent Hotfix",
  "version": "1.0",
  "description": "Production incidents with 1 approver, 2h timeout, immediate escalation",
  "stages": [
    {
      "id": "draft",
      "name": "Incident",
      "description": "Production incident created",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["IncidentCreated"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "To Do"
    },
    {
      "id": "approval",
      "name": "Manager Approval",
      "description": "Urgent managerial review",
      "approvers": ["role:manager"],
      "requiredApprovals": 1,
      "autoTransitionOn": [],
      "timeout": 7200,
      "timeoutUnit": "seconds",
      "escalateAfterTimeout": true,
      "escalateTo": ["role:cto"],
      "notifications": ["email"],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "deploy",
      "name": "Deploy",
      "description": "Emergency production deployment",
      "approvers": [],
      "requiredApprovals": 0,
      "autoTransitionOn": ["ApprovedByAll"],
      "timeout": null,
      "notifications": ["email"],
      "syncJiraStatus": "Done"
    }
  ]
}'::jsonb, now() - interval '30 days', now() - interval '30 days')
ON CONFLICT (template_key) DO NOTHING;

-- 2. Demo Workflow Instances for existing WorkItems
-- PROJ-365: Standard Approval, in 'proposal' stage, awaiting Paul (Tom already approved)
INSERT INTO workflow_instances (id, work_item_id, template_id, current_stage, stage_entered_at, created_at, updated_at)
SELECT 'c1000000-0000-0000-0000-000000000365', w.id, t.id, 'proposal', now() - interval '1 day', now() - interval '4 days', now() - interval '1 day'
FROM work_item w, workflow_templates t
WHERE w.key = 'PROJ-365' AND t.template_key = 'standard-approval'
ON CONFLICT (work_item_id) DO NOTHING;

-- PROJ-370: Security Review, in 'security-review' stage
INSERT INTO workflow_instances (id, work_item_id, template_id, current_stage, stage_entered_at, created_at, updated_at)
SELECT 'c1000000-0000-0000-0000-000000000370', w.id, t.id, 'security-review', now() - interval '20 hours', now() - interval '2 days', now() - interval '20 hours'
FROM work_item w, workflow_templates t
WHERE w.key = 'PROJ-370' AND t.template_key = 'security-review'
ON CONFLICT (work_item_id) DO NOTHING;

-- PROJ-368: Standard Approval, in 'approved' stage
INSERT INTO workflow_instances (id, work_item_id, template_id, current_stage, stage_entered_at, created_at, updated_at)
SELECT 'c1000000-0000-0000-0000-000000000368', w.id, t.id, 'approved', now() - interval '3 hours', now() - interval '9 days', now() - interval '3 hours'
FROM work_item w, workflow_templates t
WHERE w.key = 'PROJ-368' AND t.template_key = 'standard-approval'
ON CONFLICT (work_item_id) DO NOTHING;

-- PROJ-358: Standard Approval, in 'approved' stage
INSERT INTO workflow_instances (id, work_item_id, template_id, current_stage, stage_entered_at, created_at, updated_at)
SELECT 'c1000000-0000-0000-0000-000000000358', w.id, t.id, 'approved', now() - interval '1 day', now() - interval '7 days', now() - interval '1 day'
FROM work_item w, workflow_templates t
WHERE w.key = 'PROJ-358' AND t.template_key = 'standard-approval'
ON CONFLICT (work_item_id) DO NOTHING;

-- PROJ-359: Fast-Track Approval, in 'deploy' stage
INSERT INTO workflow_instances (id, work_item_id, template_id, current_stage, stage_entered_at, created_at, updated_at)
SELECT 'c1000000-0000-0000-0000-000000000359', w.id, t.id, 'deploy', now() - interval '1 day', now() - interval '5 days', now() - interval '1 day'
FROM work_item w, workflow_templates t
WHERE w.key = 'PROJ-359' AND t.template_key = 'fast-track'
ON CONFLICT (work_item_id) DO NOTHING;

-- 3. Demo Approvals
-- PROJ-365: Tom approved in proposal stage
INSERT INTO workflow_approvals (id, workflow_instance_id, persona_id, decision, comment, decided_at, created_at)
SELECT gen_random_uuid(), i.id, 'tom', 'APPROVED', 'Architektur & Schnittstellen geprüft, freigegeben.', now() - interval '18 hours', now() - interval '18 hours'
FROM workflow_instances i
WHERE i.id = 'c1000000-0000-0000-0000-000000000365';

-- PROJ-368: Tom and Paul both approved
INSERT INTO workflow_approvals (id, workflow_instance_id, persona_id, decision, comment, decided_at, created_at)
SELECT gen_random_uuid(), i.id, 'tom', 'APPROVED', 'Architektur sauber.', now() - interval '5 hours', now() - interval '5 hours'
FROM workflow_instances i
WHERE i.id = 'c1000000-0000-0000-0000-000000000368';

INSERT INTO workflow_approvals (id, workflow_instance_id, persona_id, decision, comment, decided_at, created_at)
SELECT gen_random_uuid(), i.id, 'paul', 'APPROVED', 'Fachlich freigegeben.', now() - interval '4 hours', now() - interval '4 hours'
FROM workflow_instances i
WHERE i.id = 'c1000000-0000-0000-0000-000000000368';

-- 4. Demo Workflow Events (Audit Trail)
-- PROJ-365: Started in draft, transitioned to proposal, approval recorded
INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'WorkflowStarted', NULL, 'draft', 'USER', '{"note": "Workflow initialisiert"}'::jsonb, now() - interval '4 days'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000365';

INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'StageChanged', 'draft', 'proposal', 'USER', '{"specVersion": 1}'::jsonb, now() - interval '1 day'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000365';

INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'ApprovalRecorded', 'proposal', 'proposal', 'USER', '{"personaId": "tom", "decision": "APPROVED"}'::jsonb, now() - interval '18 hours'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000365';

-- PROJ-368: Started in draft -> proposal -> approved
INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'WorkflowStarted', NULL, 'draft', 'USER', '{"note": "Workflow initialisiert"}'::jsonb, now() - interval '9 days'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000368';

INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'StageChanged', 'draft', 'proposal', 'USER', '{"specVersion": 1}'::jsonb, now() - interval '2 days'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000368';

INSERT INTO workflow_events (id, workflow_instance_id, event_type, from_stage, to_stage, triggered_by, details, created_at)
SELECT gen_random_uuid(), i.id, 'StageChanged', 'proposal', 'approved', 'EVENT', '{"reason": "ApprovedByAll"}'::jsonb, now() - interval '3 hours'
FROM workflow_instances i WHERE i.id = 'c1000000-0000-0000-0000-000000000368';
