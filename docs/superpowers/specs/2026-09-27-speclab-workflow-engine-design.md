# SpecLab Workflow Engine Design

**Date:** 2026-09-27  
**Status:** Design Review  
**Approach:** Lightweight State Machine with Template-Based Workflows  

---

## 1. Executive Summary

SpecLab needs a **workflow engine** to visualize and enforce approval gates across the feature lifecycle (brainstorm → grill → proposal → approval → deploy). The engine uses **versioned JSON templates** stored in git, tracks workflow state in the database, and fires domain events to trigger transitions and notifications.

**Key principle:** Workflows are templates, not custom code. REs select or clone pre-built workflows (standard approval, fast-track, security review, urgent hotfix) and assign them to features.

---

## 2. Problem & Goals

**Problem:**
- Currently, feature progression is implicit (JIRA status, spec state, approval state) scattered across modules
- No visual gate enforcement or approval coordination
- REs can't easily see who needs to approve what, when, or enforce timeouts

**Goals:**
1. Visualize feature progression through approval stages
2. Enforce approval gates (pause until required approvals are met)
3. Auto-notify approvers and track decisions
4. Integrate seamlessly with existing event-driven architecture
5. Keep implementation simple (template-based, not a full BPM engine)

---

## 3. Architecture

### 3.1 Three Core Components

#### **Workflow Template** (Versioned in Git)
- JSON file defining stages, approvers, rules, timeouts
- Stored in `backend/src/main/resources/workflows/` or database (both supported)
- Versioned like specs (can reference specific template version per feature)
- Example templates shipped: `standard-approval.json`, `fast-track.json`, `security-review.json`, `urgent-hotfix.json`
- User can clone template and customize per feature or organization

#### **Workflow Instance** (Database)
- One instance per feature (FK to feature ID)
- Tracks: current stage, stage entered/exited timestamps, approver decisions, template version
- Immutable history: all transitions and approvals logged for audit

#### **Workflow Service** (Application Layer)
- Listens to domain events (e.g., `SpecSubmitted`, `SpecGrilled`)
- Transitions stages based on events or manual approval
- Validates gates: checks if required approvals are met before advancing
- Fires new events: `WorkflowStageChanged`, `ApprovalRequired`, `ApprovalDenied`
- Manages notifications and timeouts

### 3.2 Integration with Existing Modules

```
Feature Module (owns feature lifecycle)
  ├─ Workflow Instance (FK to feature)
  ├─ Domain Events (SpecSubmitted, SpecGrilled, ...)
  │   └─ Workflow Service listens and transitions stages
  └─ Notifications (triggered by WorkflowStageChanged)

Spec Module
  └─ SpecSubmitted event → Workflow auto-transitions (if configured)

Approval Module
  └─ Approval decisions → Workflow approvals (one source of truth)

Release Module
  └─ Deploy stage → Can trigger deployment automation

JIRA Sync
  └─ Workflow stage → JIRA status (bidirectional)
```

---

## 4. Workflow Template Structure

### 4.1 JSON Schema

```json
{
  "id": "standard-approval",
  "name": "Standard Approval",
  "version": "1.0",
  "description": "Brainstorm → Grill → Proposal → Approval → Deploy",
  "stages": [
    {
      "id": "draft",
      "name": "Brainstorm & Grill",
      "description": "Feature is being researched and clarified",
      "approvers": [],
      "autoTransitionOn": ["SpecGrilled"],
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
      "approvers": [],
      "autoTransitionOn": ["ApprovedByAll"],
      "timeout": null,
      "notifications": [],
      "syncJiraStatus": "In Review"
    },
    {
      "id": "deploy",
      "name": "Deployment",
      "approvers": [],
      "autoTransitionOn": ["DeploymentTriggered"],
      "timeout": null,
      "notifications": ["email"],
      "syncJiraStatus": "Done"
    }
  ]
}
```

### 4.2 Built-In Templates

| Template | Use Case | Key Features |
|----------|----------|--------------|
| **standard-approval** | Default for features | 2 approvers, 48h timeout per stage, escalation |
| **fast-track** | Low-risk improvements | 1 approver, 24h timeout, skip some stages |
| **security-review** | Auth, data, compliance | Add security team gate, 72h review window |
| **urgent-hotfix** | Production incidents | 1 approver, 2h timeout, escalate immediately |

---

## 5. Backend Implementation

### 5.1 New Module: `workflow`

**Package Structure:**
```
backend/src/main/java/de/acme/speclab/workflow/
├── domain/
│   ├── WorkflowTemplate.java
│   ├── WorkflowInstance.java
│   ├── WorkflowStage.java
│   ├── ApprovalDecision.java
│   └── WorkflowEvents.java
├── application/
│   ├── WorkflowService.java
│   ├── ApprovalService.java
│   ├── NotificationService.java
│   └── TemplateService.java
├── infrastructure/
│   ├── WorkflowTemplateRepository.java
│   ├── WorkflowInstanceRepository.java
│   └── ApprovalDecisionRepository.java
└── api/
    └── WorkflowController.java
```

### 5.2 Key Services

#### **WorkflowService**
- `transitionStage(workflowInstanceId, targetStage)` — validate gate, advance stage
- `recordApproval(workflowInstanceId, approverUserId, decision, comment)` — log approval
- `checkApprovalGate(stage)` — check if required approvals met
- `getWorkflowStatus(featureId)` — return current state + approvers + history
- Listen to domain events and auto-transition where configured

#### **NotificationService**
- Send notifications when workflow enters approval stage
- Include quick-action link: "Review & Approve"
- Track notification sent/read status
- Escalation notifications if timeout approaching

#### **TemplateService**
- Load built-in templates from resources
- Store custom templates in database (if user creates custom workflows)
- Clone & customize existing templates
- Validate template JSON schema

### 5.3 Event Listeners

```java
@Component
public class WorkflowEventListener {
  
  @EventListener
  void onSpecSubmitted(SpecSubmitted event) {
    // Auto-transition from draft → proposal if template configured
    workflowService.autoTransitionIfConfigured(
      event.getFeatureId(), "SpecSubmitted"
    );
  }
  
  @EventListener
  void onSpecGrilled(SpecGrilled event) {
    // Auto-transition from draft → proposal
    workflowService.transitionStage(
      event.getFeatureId(), "proposal"
    );
  }
}
```

### 5.4 Database Schema

```sql
-- Workflow Templates (immutable, versioned)
CREATE TABLE workflow_templates (
  id UUID PRIMARY KEY,
  template_key VARCHAR(50) UNIQUE,
  name VARCHAR(200),
  version VARCHAR(20),
  definition JSONB NOT NULL,
  created_at TIMESTAMP,
  updated_at TIMESTAMP
);

-- Workflow Instances (one per feature)
CREATE TABLE workflow_instances (
  id UUID PRIMARY KEY,
  feature_id UUID UNIQUE REFERENCES features(id),
  template_id UUID REFERENCES workflow_templates(id),
  current_stage VARCHAR(50),
  stage_entered_at TIMESTAMP,
  created_at TIMESTAMP,
  updated_at TIMESTAMP
);

-- Approval Decisions (audit log)
CREATE TABLE workflow_approvals (
  id UUID PRIMARY KEY,
  workflow_instance_id UUID REFERENCES workflow_instances(id),
  approver_id UUID REFERENCES users(id),
  decision ENUM('APPROVED', 'REJECTED', 'ABSTAIN'),
  comment TEXT,
  decided_at TIMESTAMP,
  created_at TIMESTAMP
);

-- Workflow Audit Trail
CREATE TABLE workflow_events (
  id UUID PRIMARY KEY,
  workflow_instance_id UUID REFERENCES workflow_instances(id),
  event_type VARCHAR(100),
  from_stage VARCHAR(50),
  to_stage VARCHAR(50),
  triggered_by VARCHAR(50),  -- 'USER', 'EVENT', 'TIMEOUT', 'ESCALATION'
  details JSONB,
  created_at TIMESTAMP
);
```

### 5.5 REST API Endpoints

```
GET    /api/workflows/templates                      # List templates
GET    /api/workflows/templates/{templateId}         # Get template details
POST   /api/workflows/templates                      # Create custom template
POST   /api/workflows/templates/{id}/clone           # Clone & customize

GET    /api/features/{featureId}/workflow            # Get workflow status
POST   /api/features/{featureId}/workflow/approve    # Submit approval decision
POST   /api/features/{featureId}/workflow/transition # Manual stage transition (admin)
GET    /api/features/{featureId}/workflow/history    # Audit trail

GET    /api/workflows/approvals/pending              # Approvals awaiting user
GET    /api/workflows/board                          # Workflow board data (all features, grouped by stage)
```

---

## 6. Frontend Implementation

### 6.1 New Components

#### **WorkflowTimeline**
- Horizontal stage visualization
- Shows: current stage (highlighted), completed stages (checkmark), upcoming stages
- Each stage shows approver avatars + decision status
- Click stage to expand approval comments

#### **WorkflowBoard**
- Kanban board: one column per stage
- Cards: feature name, priority, assignee, time in stage
- Filters: "Awaiting my approval", "Blocked", "Overdue"
- Drag-drop disabled (prevent accidental moves; require approval decision)
- Real-time updates via WebSocket

#### **ApprovalModal**
- Quick approval UI when user is assigned approver
- Shows: spec summary, approval question, comment field
- Buttons: "Approve", "Request Changes", "Abstain"
- After decision: modal closes, card updates on board instantly

#### **TemplateSelector**
- When creating feature: show template options with descriptions
- Allow clone & customize for advanced users
- Default to "standard-approval"

#### **WorkflowStatus**
- Embedded in Feature Detail page
- Shows current stage, approvers, timeline, approval history

### 6.2 UI Layout

**Feature Detail Page (new section):**
```
┌─────────────────────────────────────────┐
│ Workflow Timeline                       │
│                                         │
│  Draft ──→ Proposal ──→ Approval ──→ Deploy → Done
│  ✓ Dec 15  ⏳ Pending  (empty)
│            👤 Lead Eng: Pending
│            👤 Prod Owner: Pending
│
│ [View All Approvals]
└─────────────────────────────────────────┘
```

**Workflow Board (new page):**
```
┌─────────────────────────────────────────────────────────────┐
│ Filters: ◆ All (23) | Awaiting Me (5) | Blocked (2)       │
├─────────────────────────────────────────────────────────────┤
│ Draft (4)  │ Proposal (6)  │ Approval (7) │ Deploy (4) │ Done (2) │
├────────────┼───────────────┼──────────────┼────────────┼──────────┤
│ PROJ-347   │ PROJ-338      │ PROJ-365     │ PROJ-356   │ PROJ-330 │
│ Payment    │ Rabatt        │ Notif        │ CSV        │ Kündig   │
│ Retry      │ codes         │ Vertr        │ Import     │          │
│ High       │ Medium        │ High         │ Low        │          │
│ Due: 2d    │ Due: 1d       │ No Deadline  │ In 3h      │          │
│            │               │              │            │          │
│ PROJ-380   │ PROJ-352      │ PROJ-357     │ PROJ-360   │ PROJ-331 │
│ Multi-lang │ OAuth         │ Rounding     │ OTel       │ TLS 1.3  │
│ Contracts  │ Timeout       │ Fehler       │            │          │
│ Medium     │ Medium        │ Medium       │            │          │
│ Due: 3d    │ Due: 5h       │ Due: 2d      │            │          │
└────────────┴───────────────┴──────────────┴────────────┴──────────┘
```

### 6.3 Real-Time Updates

- Backend emits `WorkflowStageChanged` event
- Frontend WebSocket listener updates state
- Re-render timeline, board, approval counts
- Show live notification toast when another user approves

### 6.4 Notification & Quick Action

When user receives approval notification:
```
📧 [In-App Notification]
"Payment Retry (PROJ-347) awaiting your approval"

[Review & Approve Button]
  ↓
Modal Opens:
┌──────────────────────────┐
│ Approve: Payment Retry   │
│ (PROJ-347)               │
│                          │
│ Spec: ...                │
│                          │
│ [Approve] [Changes] [Skip]
│                          │
│ Comment: ___________     │
└──────────────────────────┘
```

---

## 7. Data Flow Example: PROJ-347 Payment Retry

**Timeline:**

| Time | Actor | Action | Backend Event | Workflow State | JIRA Status |
|------|-------|--------|---------------|----------------|-------------|
| 09:00 | RE | Create feature PROJ-347 + select template | `FeatureCreated` | draft | To Do |
| 09:15 | RE | Run /brainstorm, answer questions | (none) | draft | To Do |
| 10:30 | RE | Submit proposal | `SpecSubmitted` | → proposal | To Do |
| 10:31 | System | Send notifications | `WorkflowStageChanged` | proposal | To Do |
| 11:00 | Lead Eng | Opens notification, reviews spec | (none) | proposal | To Do |
| 11:15 | Lead Eng | Clicks "Approve" | `ApprovalDecided` | proposal | To Do |
| 12:00 | Prod Owner | Clicks "Approve" | `ApprovalDecided` (2/2) | → approved | In Review |
| 12:01 | System | Auto-transition | `WorkflowStageChanged` | approved | In Review |
| 14:00 | Release Mgr | Trigger deployment | `DeploymentTriggered` | → deploy | In Review |
| 14:30 | System | Deployment complete | `DeploymentCompleted` | → done | Done |

**Data in Database:**

```sql
-- workflow_instances
id: wf-123
feature_id: f-347
template_id: tmpl-standard
current_stage: deploy
stage_entered_at: 2026-09-27 14:00:00

-- workflow_approvals
{ approver: lead_eng, decision: APPROVED, decided_at: 11:15 }
{ approver: prod_owner, decision: APPROVED, decided_at: 12:00 }

-- workflow_events
{ event: SpecSubmitted, from_stage: draft, to_stage: proposal, at: 10:30 }
{ event: ApprovalDecided, stage: proposal, count: 1/2, at: 11:15 }
{ event: ApprovalDecided, stage: proposal, count: 2/2, at: 12:00, triggers: stage_advance }
{ event: StageChanged, from: proposal, to: approved, at: 12:01 }
```

---

## 8. Error Handling & Edge Cases

### 8.1 Approval Rejection

If Product Owner rejects:
- Workflow pauses at approval stage
- `ApprovalDenied` event fires
- System sends notification to RE + Lead Eng with rejection comment
- RE can click "Re-submit" to re-enter proposal stage
- Approval history shows rejection + allows new submission

### 8.2 Timeout & Escalation

If approval stage takes >48 hours:
- Timeout job fires hourly
- 24h before timeout: warning notification to approvers
- At timeout: escalation notification to manager
- Manager can: override approval, extend deadline, or cancel feature

### 8.3 Concurrent Approvals

Two approvers reviewing simultaneously:
- Each decision is logged immediately (transactional)
- WebSocket push ensures both see updates in real-time
- No race condition: gate check counts final approvals atomically

### 8.4 Workflow Reassignment

Mid-flow, RE can reassign to different template (e.g., emergency escalation):
- Transition to new template's first stage
- Old approvals are archived (not discarded)
- New stage sends fresh notifications to new approvers
- Audit trail shows reassignment event

### 8.5 Permission Checks

- Only assigned approvers can approve a stage
- Only feature owner or admins can reassign workflow
- Only assigned stage owner can manually advance (if admin override needed)
- All actions logged for audit

---

## 9. Testing Strategy

### 9.1 Unit Tests

- **WorkflowService:** Test stage transitions, gate validation, event emission
- **ApprovalService:** Test approval recording, decision logic, count validation
- **TemplateService:** Test template loading, validation, cloning
- **NotificationService:** Test notification assembly (no email sending in unit tests)

### 9.2 Integration Tests

- **WorkflowEventListener:** Test event-driven transitions (e.g., SpecSubmitted → stage advance)
- **API Endpoints:** Test workflow status retrieval, approval submission, board data
- **Database:** Test workflow instance creation, approval logging, event trail
- **JIRA Sync:** Test stage → JIRA status mapping (mock JIRA API)

### 9.3 E2E Tests

- **Full workflow:** Create feature → select template → run through all stages → verify JIRA sync
- **Approval flow:** User receives notification → clicks quick-action → approves → board updates
- **Rejection & re-submit:** Reject approval → RE re-submits → new notification sent
- **Timeout & escalation:** Time out approval → escalation triggered → verify notification

### 9.4 Test Data

- Use existing demo data factory to create features with workflows
- Pre-seed templates in test database
- Create test users with different roles (lead-engineer, product-owner, manager)

---

## 10. Deployment & Rollout

### 10.1 Phases

**Phase 1: Backend Only (Week 1)**
- Deploy workflow module + API endpoints
- Migrate existing features to "standard-approval" template
- No UI yet; verify via API tests

**Phase 2: Frontend Beta (Week 2)**
- Deploy WorkflowTimeline + ApprovalModal components
- Show workflow on feature detail page (read-only first)
- Release to early adopters

**Phase 3: Full Frontend (Week 3)**
- Deploy WorkflowBoard + TemplateSelector
- Enable workflow-based approval
- Retire old approval UI

### 10.2 Feature Flags

- `workflow.enabled` — enable/disable workflow engine (gradual rollout)
- `workflow.board.enabled` — enable workflow board view
- `workflow.auto-approve` — allow automatic stage transitions

### 10.3 Data Migration

- Create workflow instances for existing features
- Map existing approval records to workflow approvals
- No data loss; old approval module still works during transition

---

## 11. Success Criteria

- ✅ Workflows visualized on feature detail page (timeline + approval status)
- ✅ Workflow board shows all features grouped by stage
- ✅ Approvers receive notifications and can approve via quick-action
- ✅ Stage transitions automatic when events fired or approvals complete
- ✅ JIRA status stays in sync with workflow stage
- ✅ All workflow actions logged for audit (compliance)
- ✅ E2E test covers full workflow from creation to deployment
- ✅ No impact on existing feature/approval workflows during rollout

---

## 12. Future Enhancements

- **Visual Workflow Designer:** Drag-drop canvas to create custom workflows (Phase 2)
- **Conditional Branching:** If/then logic based on feature type or risk level
- **Parallel Approvals:** Multiple independent approval paths (e.g., security AND product approval)
- **Workflow Metrics:** Time in each stage, approval velocity, bottleneck detection
- **Integration:** Slack notifications, Slack approval actions
- **Delegation:** Approver can delegate approval to another user

---

## 13. Open Questions / Decisions

1. **Template Storage:** In-database (more flexible) or in git (immutable, version-controlled)?
   - **Decision:** Start with git (aligns with OpenSpec philosophy), allow DB storage for custom templates later.

2. **Auto-Transitions:** Which events should trigger automatic stage advances?
   - **Decision:** `SpecSubmitted` → proposal, `ApprovedByAll` → approved, `DeploymentTriggered` → deploy. Others manual.

3. **Notification Channel:** Email, in-app, Slack, or all?
   - **Decision:** Email + in-app initially. Slack integration in Phase 2.

4. **Approval Time Window:** Global timeout (48h) or per-template?
   - **Decision:** Per-template (in template JSON). Allow override per feature.

---

## Appendix A: Template Examples

### standard-approval.json
See section 4.1 above.

### fast-track.json
```json
{
  "id": "fast-track",
  "name": "Fast-Track Approval",
  "stages": [
    { "id": "draft", "name": "Draft", "autoTransitionOn": ["SpecSubmitted"] },
    {
      "id": "approval",
      "name": "Lead Review",
      "approvers": ["role:lead-engineer"],
      "requiredApprovals": 1,
      "timeout": 86400,
      "notifications": ["email"]
    },
    { "id": "deploy", "name": "Deploy", "autoTransitionOn": ["ApprovedByAll"] }
  ]
}
```

### urgent-hotfix.json
```json
{
  "id": "urgent-hotfix",
  "name": "Urgent Hotfix",
  "stages": [
    { "id": "draft", "name": "Incident", "autoTransitionOn": ["IncidentCreated"] },
    {
      "id": "approval",
      "name": "Manager Approval",
      "approvers": ["role:manager"],
      "requiredApprovals": 1,
      "timeout": 7200,
      "escalateAfterTimeout": true,
      "escalateTo": ["role:cto"]
    },
    { "id": "deploy", "name": "Deploy", "autoTransitionOn": ["ApprovedByAll"] }
  ]
}
```

---

**End of Design Document**
