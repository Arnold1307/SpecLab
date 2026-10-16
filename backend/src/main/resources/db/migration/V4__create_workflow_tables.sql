-- Workflow Templates: immutable, versioned workflow definitions
CREATE TABLE workflow_templates (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  template_key VARCHAR(50) NOT NULL UNIQUE,
  name VARCHAR(200) NOT NULL,
  version VARCHAR(20) NOT NULL,
  definition JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Workflow Instances: one per work_item, tracks current stage
CREATE TABLE workflow_instances (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  work_item_id UUID NOT NULL UNIQUE,
  template_id UUID NOT NULL REFERENCES workflow_templates(id),
  current_stage VARCHAR(50) NOT NULL,
  stage_entered_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (work_item_id) REFERENCES work_item(id) ON DELETE CASCADE
);

-- Approval Decisions: audit log of approval decisions per stage
CREATE TABLE workflow_approvals (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  workflow_instance_id UUID NOT NULL,
  persona_id VARCHAR(32) NOT NULL,
  decision VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED', 'ABSTAIN')),
  comment TEXT,
  decided_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (workflow_instance_id) REFERENCES workflow_instances(id) ON DELETE CASCADE,
  FOREIGN KEY (persona_id) REFERENCES persona(id) ON DELETE CASCADE
);

-- Workflow Audit Trail: immutable log of workflow state changes
CREATE TABLE workflow_events (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  workflow_instance_id UUID NOT NULL,
  event_type VARCHAR(100) NOT NULL,
  from_stage VARCHAR(50),
  to_stage VARCHAR(50),
  triggered_by VARCHAR(50) NOT NULL CHECK (triggered_by IN ('USER', 'EVENT', 'TIMEOUT', 'ESCALATION')),
  details JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (workflow_instance_id) REFERENCES workflow_instances(id) ON DELETE CASCADE
);

-- Indexes for query performance
CREATE INDEX idx_workflow_instances_work_item_id ON workflow_instances(work_item_id);
CREATE INDEX idx_workflow_instances_template_id ON workflow_instances(template_id);
CREATE INDEX idx_workflow_instances_current_stage ON workflow_instances(current_stage);
CREATE INDEX idx_workflow_approvals_workflow_instance_id ON workflow_approvals(workflow_instance_id);
CREATE INDEX idx_workflow_approvals_persona_id ON workflow_approvals(persona_id);
CREATE INDEX idx_workflow_approvals_decided_at ON workflow_approvals(decided_at);
CREATE INDEX idx_workflow_events_workflow_instance_id ON workflow_events(workflow_instance_id);
CREATE INDEX idx_workflow_events_created_at ON workflow_events(created_at);
