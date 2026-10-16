import { getPersonaId } from '@/app/PersonaProvider';
import { ApiError, toApiError } from './problem';
import type {
  WorkflowTemplate,
  WorkflowStatusView,
  WorkflowEventView,
  PendingApprovalView,
  WorkflowBoardView,
  CreateTemplatePayload,
  CloneTemplatePayload,
  ApprovePayload,
  TransitionPayload,
  StartWorkflowPayload,
} from './workflowTypes';

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers || {});
  headers.set('X-Persona', getPersonaId());
  if (options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(path, { ...options, headers });
  if (!response.ok) {
    let errorBody: unknown;
    try {
      errorBody = await response.json();
    } catch {
      errorBody = null;
    }
    throw toApiError(response, errorBody);
  }

  if (response.status === 204) {
    return undefined as unknown as T;
  }

  const data = await response.json();
  if (data === null || data === undefined) {
    throw new ApiError(500, 'Ungültiges API-Response', 'Der Server hat eine leere Antwort gesendet.');
  }
  return data as T;
}

export const workflowApi = {
  // Templates
  getTemplates: (): Promise<WorkflowTemplate[]> =>
    request<WorkflowTemplate[]>('/api/workflows/templates'),

  getTemplate: (templateId: string): Promise<WorkflowTemplate> =>
    request<WorkflowTemplate>(`/api/workflows/templates/${encodeURIComponent(templateId)}`),

  createTemplate: (payload: CreateTemplatePayload): Promise<WorkflowTemplate> =>
    request<WorkflowTemplate>('/api/workflows/templates', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  cloneTemplate: (templateId: string, payload: CloneTemplatePayload): Promise<WorkflowTemplate> =>
    request<WorkflowTemplate>(`/api/workflows/templates/${encodeURIComponent(templateId)}/clone`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  // Feature / WorkItem Workflow Instance
  getWorkflowStatus: (featureId: string): Promise<WorkflowStatusView> =>
    request<WorkflowStatusView>(`/api/features/${encodeURIComponent(featureId)}/workflow`),

  startWorkflow: (featureId: string, payload: StartWorkflowPayload): Promise<WorkflowStatusView> =>
    request<WorkflowStatusView>(`/api/features/${encodeURIComponent(featureId)}/workflow`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  recordApproval: (featureId: string, payload: ApprovePayload): Promise<WorkflowStatusView> =>
    request<WorkflowStatusView>(`/api/features/${encodeURIComponent(featureId)}/workflow/approve`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  transitionWorkflow: (featureId: string, payload: TransitionPayload): Promise<WorkflowStatusView> =>
    request<WorkflowStatusView>(`/api/features/${encodeURIComponent(featureId)}/workflow/transition`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  resubmitWorkflow: (featureId: string): Promise<WorkflowStatusView> =>
    request<WorkflowStatusView>(`/api/features/${encodeURIComponent(featureId)}/workflow/resubmit`, {
      method: 'POST',
    }),

  getWorkflowHistory: (featureId: string): Promise<WorkflowEventView[]> =>
    request<WorkflowEventView[]>(`/api/features/${encodeURIComponent(featureId)}/workflow/history`),

  // Pending Approvals & Board
  getPendingApprovals: (personaId?: string): Promise<PendingApprovalView[]> => {
    const query = personaId ? `?personaId=${encodeURIComponent(personaId)}` : '';
    return request<PendingApprovalView[]>(`/api/workflows/approvals/pending${query}`);
  },

  getWorkflowBoard: (filter: 'ALL' | 'AWAITING_ME' | 'BLOCKED' = 'ALL'): Promise<WorkflowBoardView> =>
    request<WorkflowBoardView>(`/api/workflows/board?filter=${encodeURIComponent(filter)}`),
};
