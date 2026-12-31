import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

export interface SubIssueRef {
  key: string;
  title: string;
  stage: string;
  stageHint: string | null;
}

export interface SubIssueView {
  parent: SubIssueRef | null;
  children: SubIssueRef[];
  total: number;
  done: number;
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

export const subIssueApi = {
  view: (key: string) => request<SubIssueView>(`/api/sub-issues/${encodeURIComponent(key)}`),
  createChild: (key: string, body: { title: string; type: string; priority: string; description?: string }) =>
    request<SubIssueRef>(`/api/sub-issues/${encodeURIComponent(key)}`, { method: 'POST', body: JSON.stringify(body) }),
  attach: (key: string, parentKey: string | null) =>
    request<void>(`/api/sub-issues/${encodeURIComponent(key)}/parent`, { method: 'PUT', body: JSON.stringify({ parentKey }) }),
};

export function useSubIssues(key: string) {
  return useQuery({ queryKey: ['sub-issues', key], queryFn: () => subIssueApi.view(key), enabled: !!key });
}

export function useSubIssueMutations(key: string) {
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: ['sub-issues'] });
  return {
    createChild: useMutation({
      mutationFn: (body: { title: string; type: string; priority: string; description?: string }) => subIssueApi.createChild(key, body),
      onSuccess: refresh,
    }),
    detach: useMutation({ mutationFn: (childKey: string) => subIssueApi.attach(childKey, null), onSuccess: refresh }),
  };
}
