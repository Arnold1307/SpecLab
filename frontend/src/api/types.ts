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
export type Stage = 'DRAFT' | 'APPROVAL' | 'IMPLEMENTATION' | 'DEV_TEST' | 'STAGING' | 'PRODUCTION';
export type Step = 'UNDERSTAND' | 'CHALLENGE' | 'GENERATE' | 'HANDOVER';

export * from './workflowTypes';
