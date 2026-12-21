import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

/** Ein Ticket im Posteingang. */
export interface TriageCard {
  key: string;
  title: string;
  description: string | null;
  category: string;
  priority: string;
  projectId: string;
  createdBy: string | null;
  createdAt: string;
}

export interface IntakePayload {
  title: string;
  type: 'Story' | 'Task' | 'Bug' | 'Epic';
  priority: 'HIGH' | 'MEDIUM' | 'LOW';
  description?: string;
  projectId?: string;
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers || {});
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  const response = await apiFetch(path, { ...options, headers });
  if (!response.ok) {
    let errorBody: unknown;
    try {
      errorBody = await response.json();
    } catch {
      errorBody = null;
    }
    throw toApiError(response, errorBody);
  }
  if (response.status === 204) return undefined as unknown as T;
  return (await response.json()) as T;
}

function projectQuery(projectId?: string): string {
  return projectId ? `?projectId=${encodeURIComponent(projectId)}` : '';
}

export const triageApi = {
  list: (projectId?: string) => request<TriageCard[]>(`/api/triage${projectQuery(projectId)}`),
  intake: (body: IntakePayload) => request<TriageCard>('/api/triage', { method: 'POST', body: JSON.stringify(body) }),
  accept: (key: string) => request<void>(`/api/triage/${encodeURIComponent(key)}/accept`, { method: 'POST' }),
  decline: (key: string, reason: string) =>
    request<void>(`/api/triage/${encodeURIComponent(key)}/decline`, { method: 'POST', body: JSON.stringify({ reason }) }),
  duplicate: (key: string, ofKey: string) =>
    request<void>(`/api/triage/${encodeURIComponent(key)}/duplicate`, { method: 'POST', body: JSON.stringify({ ofKey }) }),
};

// Projektbezogen: die Projekt-ID steht im Schlüssel, damit ein Projektwechsel keine alten Einträge zeigt.
export const triageKeys = {
  list: (projectId?: string) => ['triage', 'project', projectId ?? 'all'] as const,
};

export function useTriage(projectId?: string) {
  return useQuery({ queryKey: ['triage', 'project', projectId ?? 'all'], queryFn: () => triageApi.list(projectId) });
}

export function useTriageMutations() {
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: ['triage'] });
  return {
    intake: useMutation({ mutationFn: triageApi.intake, onSuccess: refresh }),
    accept: useMutation({ mutationFn: triageApi.accept, onSuccess: () => { void refresh(); void qc.invalidateQueries({ queryKey: ['board'] }); } }),
    decline: useMutation({ mutationFn: (v: { key: string; reason: string }) => triageApi.decline(v.key, v.reason), onSuccess: refresh }),
    duplicate: useMutation({ mutationFn: (v: { key: string; ofKey: string }) => triageApi.duplicate(v.key, v.ofKey), onSuccess: refresh }),
  };
}
