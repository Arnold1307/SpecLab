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
};

export type ApprovalDecision = {
  id: string;
  workflowInstanceId: string;
  personaId: string;
  decision: 'APPROVED' | 'REJECTED' | 'ABSTAIN';
  comment?: string | null;
  decidedAt: string;
};

export type ApprovalGateStatus = {
  stageId: string;
  requiredApprovals: number;
  approvalCount: number;
  rejectionCount: number;
  gateMet: boolean;
  paused: boolean;
  decisions: ApprovalDecision[];
};

export type StageInfoView = {
  id: string;
  name: string;
  description?: string | null;
  approvers: string[];
  requiredApprovals: number;
  timeout?: number | null;
  timeoutUnit?: string | null;
  syncJiraStatus?: string | null;
};

export type WorkflowStatusView = {
  instanceId: string;
  workItemId: string;
  ticketKey: string;
  title: string;
  templateKey: string;
  currentStage: string;
  stageEnteredAt: string;
  stages: StageInfoView[];
  gateStatus?: ApprovalGateStatus | null;
  latestDecisions: ApprovalDecision[];
  paused: boolean;
  blocked: boolean;
  createdAt: string;
};

export type WorkflowEventView = {
  id: string;
  instanceId: string;
  eventType: string;
  triggeredBy: string;
  details?: string | null;
  createdAt: string;
};

export type PendingApprovalView = {
  instanceId: string;
  workItemId: string;
  ticketKey: string;
  title: string;
  currentStage: string;
  stageEnteredAt: string;
  requiredApprovals: number;
  currentApprovals: number;
  approvers: string[];
  deadline?: string | null;
};

export type BoardCardView = {
  instanceId: string;
  workItemId: string;
  ticketKey: string;
  title: string;
  priority: string;
  currentStage: string;
  stageEnteredAt: string;
  timeInStageSeconds: number;
  gateMet: boolean;
  paused: boolean;
  requiredApprovals: number;
  currentApprovals: number;
  approvers: string[];
  deadline?: string | null;
  isOverdue: boolean;
};

export type BoardColumnView = {
  stageId: string;
  stageName: string;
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
};

export type CloneTemplatePayload = {
  newKey: string;
  newName: string;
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
