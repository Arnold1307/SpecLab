import type { components } from './schema';
type S = components['schemas'];

export type TicketView = S['TicketView'];
export type TicketDetail = S['TicketDetail'];
export type WorkItemView = S['WorkItemView'];
export type BoardView = S['BoardView'];
export type CardView = S['CardView'];
export type MyDayView = S['MyDayView'];
export type MyTask = S['MyTask'];
export type TimelineEntry = S['TimelineEntry'];
export type SessionView = S['SessionView'];
export type MessageView = S['MessageView'];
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
export type DemoStatus = S['DemoStatus'];
export type Stage = NonNullable<S['WorkItemView']['stage']>;
export type Step = 'UNDERSTAND' | 'CHALLENGE' | 'GENERATE' | 'HANDOVER';

export type ProjectRole = 'PROJECT_ADMIN' | 'DEV' | 'PO';

export type ProjectView = {
  id: string;
  key: string;
  name: string;
  description?: string;
  defaultWorkflowTemplate: string;
  archived: boolean;
  createdAt: string;
  updatedAt: string;
};

export type ProjectDetailView = ProjectView & {
  myRoles: ProjectRole[];
};

export type ProjectMembershipView = {
  projectId: string;
  personaId: string;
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
