import { useQuery } from '@tanstack/react-query';
import { apiFetch } from './client';
import { ApiError, type ProblemBody } from './problem';

/** Field names are the stable values of the backend's RequirementChange.fields. */
export type ChangedField = 'TITLE' | 'TEXT' | 'SOURCES' | 'DEPENDENCIES' | 'SCENARIOS';

/** Old and new wording of a changed TITLE or TEXT field. */
export interface TextChange {
  field: 'TITLE' | 'TEXT' | 'WHY' | 'WHAT';
  before: string;
  after: string;
}

export interface SpecComparison {
  fromVersion: number;
  toVersion: number;
  purposeChanged: boolean;
  scopeChanged: boolean;
  purposeChange: TextChange | null;
  scopeChange: TextChange | null;
  addedRequirements: string[];
  removedRequirements: string[];
  changedRequirements: {
    requirement: string;
    fields: ChangedField[];
    textChanges: TextChange[];
    sourcesBefore: string[];
    sourcesAfter: string[];
  }[];
  addedAssumptions: string[];
  removedAssumptions: string[];
}

export async function getSpecComparison(vid: string, otherVid: string): Promise<SpecComparison> {
  const res = await apiFetch(`/api/specs/${vid}/compare/${otherVid}`);
  if (!res.ok) {
    const body = (await res.json().catch(() => undefined)) as ProblemBody | undefined;
    throw new ApiError(res.status, body?.title ?? 'Fehler', body?.detail ?? `Anfrage fehlgeschlagen (${res.status})`);
  }
  return (await res.json()) as SpecComparison;
}

export const useSpecComparison = (vid: string, otherVid: string | undefined) =>
  useQuery({
    queryKey: ['spec-compare', vid, otherVid],
    enabled: !!otherVid,
    queryFn: () => getSpecComparison(vid, otherVid!),
  });
