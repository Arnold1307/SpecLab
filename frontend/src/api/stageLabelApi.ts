import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

export interface StageLabelColumn {
  stage: string;
  defaultLabel: string;
  label: string;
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

export function useStageLabels(projectId?: string) {
  return useQuery({
    queryKey: ['stage-labels', 'project', projectId ?? 'all'],
    queryFn: () => request<StageLabelColumn[]>(`/api/stage-labels${projectId ? `?projectId=${encodeURIComponent(projectId)}` : ''}`),
  });
}

export function useRenameStageLabel(projectId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (v: { stage: string; label: string }) =>
      request<void>(`/api/stage-labels?projectId=${encodeURIComponent(projectId)}`, { method: 'PUT', body: JSON.stringify(v) }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['stage-labels'] });
      void qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}
