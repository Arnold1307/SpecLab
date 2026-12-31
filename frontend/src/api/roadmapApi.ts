import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

export interface RoadmapItem {
  key: string;
  title: string;
  stage: string;
  stageHint: string | null;
}

export interface Milestone {
  id: string;
  name: string;
  description: string | null;
  targetOn: string;
  progress: { total: number; done: number; percent: number };
  items: RoadmapItem[];
}

export interface WorkItemListRow {
  key: string;
  title: string;
  stage: string;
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

export const roadmapApi = {
  list: (projectId?: string) => request<Milestone[]>(`/api/roadmap${projectId ? `?projectId=${encodeURIComponent(projectId)}` : ''}`),
  workItems: (projectId?: string) => request<WorkItemListRow[]>(`/api/work-items${projectId ? `?projectId=${encodeURIComponent(projectId)}` : ''}`),
  create: (body: { projectId: string; name: string; description?: string; targetOn: string }) =>
    request<{ id: string }>('/api/roadmap', { method: 'POST', body: JSON.stringify(body) }),
  update: (id: string, body: { name: string; description?: string; targetOn: string }) =>
    request<void>(`/api/roadmap/${id}`, { method: 'PUT', body: JSON.stringify(body) }),
  assign: (key: string, milestoneId: string | null) =>
    request<void>(`/api/roadmap/items/${encodeURIComponent(key)}`, { method: 'PUT', body: JSON.stringify({ milestoneId }) }),
};

export function useRoadmap(projectId?: string) {
  return useQuery({ queryKey: ['roadmap', 'project', projectId ?? 'all'], queryFn: () => roadmapApi.list(projectId) });
}

export function useRoadmapItems(projectId?: string) {
  return useQuery({ queryKey: ['roadmap-items', 'project', projectId ?? 'all'], queryFn: () => roadmapApi.workItems(projectId) });
}

export function useRoadmapMutations() {
  const qc = useQueryClient();
  const refresh = () => {
    void qc.invalidateQueries({ queryKey: ['roadmap'] });
    void qc.invalidateQueries({ queryKey: ['roadmap-items'] });
  };
  return {
    create: useMutation({ mutationFn: roadmapApi.create, onSuccess: refresh }),
    update: useMutation({ mutationFn: (v: { id: string; name: string; description?: string; targetOn: string }) => roadmapApi.update(v.id, v), onSuccess: refresh }),
    assign: useMutation({ mutationFn: (v: { key: string; milestoneId: string | null }) => roadmapApi.assign(v.key, v.milestoneId), onSuccess: refresh }),
  };
}
