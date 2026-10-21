import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

/**
 * Hand-typed: the retro endpoints are not in schema.d.ts yet (regenerate with npm run api:gen once the backend runs).
 * Mirrors RetroView of the retro module.
 */
export type ProposalState = 'OPEN' | 'ALREADY_PROPOSED' | 'ACCEPTED' | 'GONE';

export interface RetroNote {
  id?: string;
  text: string;
  source: string | null;
}

export interface RetroRef {
  ref: string;
  label: string;
}

export interface RetroProposal {
  kind: string;
  title: string;
  knowledgeId: string | null;
  state: ProposalState;
}

export interface RetroFinding {
  id: string;
  text: string;
  refs: RetroRef[];
  proposal?: RetroProposal | null;
}

export interface RetroView {
  id: string;
  createdAt: string;
  startedBy: string;
  startedByName: string;
  model: string;
  notes: RetroNote[];
  findings: RetroFinding[];
}

export interface StartRetroInput {
  notes: Array<{ text: string; source?: string }>;
  modelRef?: { provider: string; modelName: string };
}

async function parse<T>(response: Response, what: string): Promise<T> {
  if (!response.ok) {
    const body: unknown = await response.json().catch(() => null);
    if (body && typeof body === 'object' && 'detail' in body) throw toApiError(response, body);
    throw new Error(`${what} fehlgeschlagen (HTTP ${response.status})`);
  }
  return (await response.json()) as T;
}

export const fetchRetros = async (key: string) =>
  parse<RetroView[]>(await apiFetch(`/api/work-items/${key}/retros`), 'Retros');

export const startRetro = async (key: string, input: StartRetroInput) =>
  parse<RetroView>(
    await apiFetch(`/api/work-items/${key}/retros`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    }),
    'Retro',
  );

export const useRetros = (key: string) =>
  useQuery({ queryKey: ['retros', key], enabled: !!key, queryFn: () => fetchRetros(key) });

export function useStartRetro(key: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: StartRetroInput) => startRetro(key, input),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['retros', key] });
      void qc.invalidateQueries({ queryKey: ['knowledge'] });
    },
  });
}
