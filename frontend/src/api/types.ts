import type { components } from './schema';
type S = components['schemas'];

export type TicketView = S['TicketView'];
export type AuditEntry = {
  seq: number; id: string; occurredAt: string; actorAccountId: string;
  actorKind: string; projectId: string | null; action: string; targetType: string;
  targetId: string; details: string; prevHash: string; hash: string;
};
export type AuditVerification = {
  valid: boolean; totalEntries: number; firstCorruptedSeq: number | null;
  headHash: string | null; message: string | null;
};
export type AuditPage = { content: AuditEntry[]; totalPages: number; totalElements: number };
export type AuditFilters = { projectId?: string; action?: string; from?: string; to?: string };
export type ComplianceTrace = {
  workItem: WorkItemView;
  specVersions: { id: string; versionNo: number; status: string; createdAt: string; mergeRequestRef: string | null }[];
  specProvenance: { specVersionId: string; versionNo: number; authorPersonaId: string | null; authorName: string | null; contentHash: string; diff: string }[];
  transitions: { from: string; to: string; personaId: string | null; at: string }[];
  workshopDecisions: { id: string; topic: string; text: string; status: string }[];
  workshopTranscript: { seq: number; sender: string; content: string; personaId: string | null; personaName: string | null; createdAt: string }[];
  approvals: { specVersionId: string; versionNo: number; approval: {
    personaId: string; personaName: string; role: string; verdict: string; at: string;
  } }[];
  release: { status: string; releasedAt: string | null; deployedToProdAt: string | null; mergeCommitSha: string | null } | null;
  auditEvents: AuditEntry[];
  gaps: { code: string; message: string; severity: string }[];
  auditHeadHash: string; generatedAt: string;
};
export type TicketDetail = S['TicketDetail'];
export type WorkItemView = S['WorkItemView'] & { projectId?: string };
export type BoardView = S['BoardView'];
export type CardView = S['CardView'];
export type MyDayView = S['MyDayView'];
export type MyTask = S['MyTask'];
export type TimelineEntry = S['TimelineEntry'];
export type SessionView = Omit<S['SessionView'], 'messages'> & { messages?: MessageView[] };
export type MessageView = S['MessageView'] & {
  recommendedAnswer?: string | null;
  modelRef?: import('./aiModels').ModelRef | null;
};
export type DecisionView = S['DecisionView'];
export type TurnResult = {
  question: MessageView | null;
  decisions: DecisionView[];
  areasDone: string[];
  readyForNextStep: boolean;
};
export type SpecView = S['SpecView'];
export type RequirementView = S['RequirementView'];
export type ScenarioView = S['ScenarioView'];
export type TaskView = S['TaskView'];
export type RepoFile = S['RepoFile'];
export type QualityReport = S['QualityReport'];
export type QualityCheck = S['Check'];
export type ReviewView = S['ReviewView'];
export type ApprovalView = S['ApprovalView'];
export type CommentView = S['CommentView'];
export type Stage = NonNullable<S['WorkItemView']['stage']>;
export type Step = 'UNDERSTAND' | 'CHALLENGE' | 'GENERATE' | 'HANDOVER';

export type ProjectRole = 'PROJECT_ADMIN' | 'DEV' | 'PO' | 'BA' | 'RE' | 'QA' | 'REVIEWER' | 'VIEWER';

export type ProjectView = {
  id: string;
  key: string;
  name: string;
  description?: string;
  defaultWorkflowTemplate: string;
  archived: boolean;
  createdAt: string;
  updatedAt: string;
  /** Rollen der angemeldeten Person in diesem Projekt (Liste der eigenen Projekte). */
  myRoles?: ProjectRole[];
};

export type ProjectDetailView = ProjectView & {
  myRoles: ProjectRole[];
};

export type ProjectMembershipView = {
  projectId: string;
  personaId: string;
  personaName: string | null;
  email: string | null;
  roles: ProjectRole[];
  source: 'MANUAL' | 'GROUP';
};

export type ProjectGroupMappingView = {
  projectId: string;
  idpGroup: string;
  roles: ProjectRole[];
};

export type ApiTokenView = {
  id: string;
  name: string;
  prefix: string;
  creatorPersonaId: string;
  projectId?: string | null;
  scopes: string[];
  createdAt: string;
  expiresAt?: string | null;
  lastUsedAt?: string | null;
  revokedAt?: string | null;
};

export type CreatedApiTokenView = ApiTokenView & {
  token: string;
};

export type SsoProviderView = {
  id: string;
  name: string;
  loginUrl: string;
};

export type SsoStatusResponse = {
  localLoginEnabled: boolean;
  providers: SsoProviderView[];
};

export * from './workflowTypes';
