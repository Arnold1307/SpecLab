import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getPersonaId } from '@/app/PersonaProvider';
import { ApiError, toApiError } from './problem';

export type PersonaSummary = {
  id: string;
  name: string;
  role: string;
  avatarColor: string;
};

export type AcceptanceView = {
  id: string;
  specVersionId: string;
  role: string;
  persona: PersonaSummary;
  status: string;
  acceptedAt: string | null;
  retestReason: string | null;
  comment: string | null;
};

export type ReleasePhaseView = {
  id: string;
  phase: string;
  phaseLabel: string;
  startedAt: string;
  completedAt: string | null;
  simulatorNotes: string | null;
  completed: boolean;
};

export type ChangelogView = {
  id: string;
  entryType: string;
  entryTypeLabel: string;
  title: string;
  description: string;
  changedBy: PersonaSummary | null;
  changedAt: string;
};

export type AskCodeResponse = {
  question: string;
  answer: string;
  sources: string[];
  model: string;
  durationMs: number;
};

export type InboxItem = {
  workItemId: string;
  key: string;
  title: string;
  taskType: 'GATE_1_APPROVAL' | 'GATE_2_ACCEPTANCE' | 'RELEASE_TO_PROD' | string;
  actionLabel: string;
  currentStage: string;
  updatedAt: string;
};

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

  const text = await response.text();
  if (!text) {
    return undefined as unknown as T;
  }
  try {
    return JSON.parse(text) as T;
  } catch {
    return text as unknown as T;
  }
}

export const useInbox = () =>
  useQuery({
    queryKey: ['inbox'],
    queryFn: () => request<InboxItem[]>('/api/inbox'),
  });

export const useAcceptances = (specId: string | undefined) =>
  useQuery({
    queryKey: ['acceptances', specId],
    enabled: Boolean(specId),
    queryFn: () => request<AcceptanceView[]>(`/api/specs/${encodeURIComponent(specId!)}/acceptance`),
  });

export function useRecordAcceptance(specId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: { role: string; comment?: string }) =>
      request<AcceptanceView[]>(`/api/specs/${encodeURIComponent(specId)}/acceptance/accept`, {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['acceptances', specId] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['inbox'] });
      qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}

export function useRequestRetest(specId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: { role: string; reason: string }) =>
      request<AcceptanceView[]>(`/api/specs/${encodeURIComponent(specId)}/acceptance/request-retest`, {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['acceptances', specId] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['inbox'] });
      qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}

export const useReleaseDemoStatus = (itemId: string | undefined) =>
  useQuery({
    queryKey: ['release-demo', itemId],
    enabled: Boolean(itemId),
    queryFn: async () => {
      try {
        return await request<ReleasePhaseView[]>(`/api/items/${encodeURIComponent(itemId!)}/releases/demo-status`);
      } catch (e) {
        if ((e as ApiError).status === 404) return [];
        throw e;
      }
    },
  });

export function useStartDemoSimulation(itemId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () =>
      request<string>(`/api/items/${encodeURIComponent(itemId)}/releases/start-demo`, {
        method: 'POST',
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['release-demo', itemId] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}

export function useReleaseToProd(itemId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () =>
      request<void>(`/api/items/${encodeURIComponent(itemId)}/releases/release-to-prod`, {
        method: 'POST',
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['release-demo', itemId] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['inbox'] });
      qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}

export const useChangelog = (specId: string | undefined) =>
  useQuery({
    queryKey: ['changelog', specId],
    enabled: Boolean(specId),
    queryFn: () => request<ChangelogView[]>(`/api/specs/${encodeURIComponent(specId!)}/archive/changelog`),
  });

export function useArchiveSpec(specId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (summary: string) =>
      request<ChangelogView[]>(`/api/specs/${encodeURIComponent(specId)}/archive`, {
        method: 'POST',
        body: JSON.stringify({ summary }),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['changelog', specId] });
      qc.invalidateQueries({ queryKey: ['spec'] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['board'] });
    },
  });
}

export function useAskTheCode(specId: string) {
  return useMutation({
    mutationFn: (question: string) =>
      request<AskCodeResponse>(`/api/specs/${encodeURIComponent(specId)}/ask-code`, {
        method: 'POST',
        body: JSON.stringify({ question }),
      }),
  });
}
