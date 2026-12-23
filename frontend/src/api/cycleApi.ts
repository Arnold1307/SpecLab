import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

export interface CycleItem {
  key: string;
  title: string;
  stage: string;
  stageHint: string | null;
  cycleId: string | null;
}

export interface CycleStats {
  total: number;
  done: number;
  inProgress: number;
  progress: number;
}

export interface CycleView {
  id: string;
  name: string;
  startsOn: string;
  endsOn: string;
  state: 'PLANNED' | 'ACTIVE' | 'CLOSED';
  stats: CycleStats;
  items: CycleItem[];
}

export interface CycleBoard {
  cycles: CycleView[];
  backlog: CycleItem[];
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

export const cycleApi = {
  board: (projectId?: string) => request<CycleBoard>(`/api/cycles${projectId ? `?projectId=${encodeURIComponent(projectId)}` : ''}`),
  create: (body: { projectId: string; name: string; startsOn: string; endsOn: string }) =>
    request<{ id: string; name: string; state: string }>('/api/cycles', { method: 'POST', body: JSON.stringify(body) }),
  start: (id: string) => request<void>(`/api/cycles/${id}/start`, { method: 'POST' }),
  close: (id: string) => request<{ moved: number; released: number; nextCycle: string | null }>(`/api/cycles/${id}/close`, { method: 'POST' }),
  assign: (key: string, cycleId: string | null) =>
    request<void>(`/api/cycles/assignments/${encodeURIComponent(key)}`, { method: 'PUT', body: JSON.stringify({ cycleId }) }),
};

export function useCycles(projectId?: string) {
  return useQuery({ queryKey: ['cycles', 'project', projectId ?? 'all'], queryFn: () => cycleApi.board(projectId) });
}

export function useCycleMutations() {
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: ['cycles'] });
  return {
    create: useMutation({ mutationFn: cycleApi.create, onSuccess: refresh }),
    start: useMutation({ mutationFn: cycleApi.start, onSuccess: refresh }),
    close: useMutation({ mutationFn: cycleApi.close, onSuccess: refresh }),
    assign: useMutation({ mutationFn: (v: { key: string; cycleId: string | null }) => cycleApi.assign(v.key, v.cycleId), onSuccess: refresh }),
  };
}
