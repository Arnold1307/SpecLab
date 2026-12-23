export type WorkflowStage = {
  id: string;
  name: string;
  description?: string;
  approvers?: string[];
  requiredApprovals?: number;
  autoTransitionOn?: string[];
  timeout?: number | null;
  timeoutUnit?: string;
  escalateAfterTimeout?: boolean;
  escalateTo?: string[];
  notifications?: string[];
  syncJiraStatus?: string;
};

export type WorkflowTemplateDefinition = {
  id: string;
  name: string;
  version: string;
  description?: string;
  stages: WorkflowStage[];
};

export type WorkflowTemplate = {
  id: string;
  templateKey: string;
  name: string;
  version: string;
  definition: string;
  createdAt: string;
  updatedAt?: string;
};

export type ApprovalDecision = {
  id?: string;
  workflowInstanceId?: string;
  personaId?: string;
  decision?: 'APPROVED' | 'REJECTED' | 'ABSTAIN';
  comment?: string | null;
  decidedAt?: string;
};

export type ApprovalDecisionView = ApprovalDecision;

export type ApprovalGateStatus = {
  stage?: string;
  stageId?: string;
  requiredApprovals?: number;
  approvalCount?: number;
  approvedCount?: number;
  rejectionCount?: number;
  gateMet?: boolean;
  met?: boolean;
  paused?: boolean;
  decisions?: ApprovalDecision[];
};

export type ApprovalGateStatusView = ApprovalGateStatus;

export type StageInfoView = {
  id?: string;
  name?: string;
  description?: string | null;
  approvers?: string[];
  requiredApprovals?: number;
  timeout?: number | null;
  timeoutUnit?: string | null;
  syncJiraStatus?: string | null;
  status?: string;
};

export type WorkflowStatusView = {
  instanceId?: string;
  workItemId?: string;
  ticketKey?: string;
  title?: string;
  templateId?: string;
  templateKey?: string;
  templateName?: string;
  currentStage?: string;
  stageEnteredAt?: string;
  stages?: StageInfoView[];
  currentGate?: ApprovalGateStatusView | null;
  gateStatus?: ApprovalGateStatus | null;
  decisions?: ApprovalDecision[];
  latestDecisions?: ApprovalDecision[];
  paused?: boolean;
  blocked?: boolean;
  createdAt?: string;
};

export type WorkflowEventView = {
  id: string;
  instanceId: string;
  eventType: string;
  triggeredBy: string;
  details?: string | null;
  createdAt: string;
};

/** Entspricht dem Backend-Record PendingApprovalView. */
export type PendingApprovalView = {
  workflowInstanceId: string;
  workItemId: string;
  workItemKey: string;
  workItemTitle: string;
  currentStage: string;
  stageEnteredAt: string;
  requiredApprovals: number;
  approvedCount: number;
};

/** Entspricht dem Backend-Record BoardCardView (GET /api/workflows/board). */
export type BoardCardView = {
  workflowInstanceId: string;
  workItemId: string;
  key: string;
  title: string;
  priority: string;
  category: string;
  currentStage: string;
  stageEnteredAt: string;
  paused: boolean;
  awaitingUser: boolean;
  approvedCount: number;
  requiredApprovals: number;
};

/** Entspricht dem Backend-Record BoardColumnView. */
export type BoardColumnView = {
  stage: string;
  label: string;
  cards: BoardCardView[];
};

export type BoardCountsView = {
  total: number;
  awaitingMe: number;
  blocked: number;
};

export type WorkflowBoardView = {
  columns: BoardColumnView[];
  counts: BoardCountsView;
};

export type CreateTemplatePayload = {
  templateKey: string;
  name: string;
  version: string;
  definition: string;
  stages?: unknown;
};

export type CloneTemplatePayload = {
  newTemplateKey?: string;
  newKey?: string;
  newName?: string;
  newVersion?: string;
};

export type ApprovePayload = {
  decision: 'APPROVED' | 'REJECTED' | 'ABSTAIN';
  comment?: string | null;
};

export type TransitionPayload = {
  targetStage: string;
  force?: boolean;
  reason?: string | null;
};

export type StartWorkflowPayload = {
  templateKey: string;
};
