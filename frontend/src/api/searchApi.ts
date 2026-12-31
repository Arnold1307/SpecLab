import { useQuery } from '@tanstack/react-query';
import { apiFetch } from './client';
import { ApiError, type ProblemBody } from './problem';

/** One search hit. The snippet marks matches with [[ and ]]; it is plain text, never HTML. */
export interface SearchHit {
  type: 'KNOWLEDGE' | 'SPEC';
  id: string;
  title: string;
  snippet: string;
  /** Knowledge kind, or "Spec KEY" for approved specs. */
  source: string;
  versionNo?: number | null;
  rank: number;
}

export type SearchTypeFilter = 'ALL' | 'KNOWLEDGE' | 'SPEC';

export async function searchProject(projectId: string, query: string, type?: SearchTypeFilter): Promise<SearchHit[]> {
  const typeParam = type && type !== 'ALL' ? `&type=${encodeURIComponent(type)}` : '';
  const res = await apiFetch(`/api/projects/${projectId}/search?q=${encodeURIComponent(query)}${typeParam}`);
  if (!res.ok) {
    const body = (await res.json().catch(() => undefined)) as ProblemBody | undefined;
    throw new ApiError(res.status, body?.title ?? 'Fehler', body?.detail ?? `Anfrage fehlgeschlagen (${res.status})`);
  }
  return (await res.json()) as SearchHit[];
}

/** Queries start at two characters; shorter input is not searched. */
export const useProjectSearch = (projectId: string | null, query: string, type?: SearchTypeFilter) =>
  useQuery({
    queryKey: ['project-search', projectId, query, type ?? 'ALL'],
    enabled: !!projectId && query.trim().length >= 2,
    queryFn: () => searchProject(projectId!, query.trim(), type),
  });
