import { apiFetch } from './client';
import { ApiError } from './problem';
import type { ProblemBody } from './problem';
import type { ModelRef } from './aiModels';

export type KnowledgeKind =
  | 'FILE'
  | 'TEXT'
  | 'SPEC'
  | 'REPO_DOC'
  | 'GLOSSARY'
  | 'DECISION'
  | 'STANDARD'
  | 'RETRO';

export type KnowledgeStatus = 'PROPOSED' | 'ACCEPTED';

export interface KnowledgeView {
  id: string;
  title: string;
  kind: KnowledgeKind;
  status?: KnowledgeStatus;
  fileName: string | null;
  sizeChars: number;
  createdBy: string;
  createdAt: string;
  originWorkItemId?: string | null;
  originSpecVersionId?: string | null;
  content?: string;
  originRetroId?: string | null;
  originWorkItemKey?: string | null;
}

export interface ReleasedSpecView {
  id: string;
  title: string;
  workItemId: string | null;
  specVersionId: string | null;
  releaseId: string | null;
  mergeRequest: string | null;
  commitSha: string | null;
  createdAt: string;
}

export interface KnowledgeDetailView extends KnowledgeView {
  content: string;
}

export interface AskResponse {
  question: string;
  answer: string;
  sources: string[];
  model: string;
  durationMs: number;
  modelRef?: ModelRef;
  assumptions?: string[];
  warnings?: string[];
}

async function handleResponse<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let errBody: ProblemBody | undefined;
    try {
      errBody = await res.json();
    } catch {
      // not JSON
    }
    throw new ApiError(
      res.status,
      errBody?.title ?? 'API-Fehler',
      errBody?.detail ?? `Anfrage fehlgeschlagen (${res.status})`,
      errBody?.fields,
    );
  }
  if (res.status === 204) {
    return undefined as unknown as T;
  }
  return res.json() as Promise<T>;
}

const base = (projectId: string) => `/api/projects/${projectId}/knowledge`;

export async function listKnowledge(projectId: string): Promise<KnowledgeView[]> {
  const res = await apiFetch(base(projectId));
  return handleResponse<KnowledgeView[]>(res);
}

export async function listProposals(projectId: string): Promise<KnowledgeView[]> {
  const res = await apiFetch(`${base(projectId)}/proposals`);
  return handleResponse<KnowledgeView[]>(res);
}

export async function createProposal(
  projectId: string,
  body: { title: string; kind?: KnowledgeKind; content: string },
): Promise<KnowledgeView> {
  const res = await apiFetch(`${base(projectId)}/proposals`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return handleResponse<KnowledgeView>(res);
}

export async function acceptProposal(
  projectId: string,
  id: string,
  body?: { title?: string; content?: string },
): Promise<KnowledgeView> {
  const res = await apiFetch(`${base(projectId)}/proposals/${id}/accept`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  });
  return handleResponse<KnowledgeView>(res);
}

export async function rejectProposal(projectId: string, id: string): Promise<void> {
  const res = await apiFetch(`${base(projectId)}/proposals/${id}`, { method: 'DELETE' });
  return handleResponse<void>(res);
}

export async function listReleasedSpecs(projectId: string): Promise<ReleasedSpecView[]> {
  const res = await apiFetch(`${base(projectId)}/specs`);
  return handleResponse<ReleasedSpecView[]>(res);
}

export async function getKnowledge(projectId: string, id: string): Promise<KnowledgeDetailView> {
  const res = await apiFetch(`${base(projectId)}/${id}`);
  return handleResponse<KnowledgeDetailView>(res);
}

export async function addKnowledgeText(
  projectId: string,
  body: { title: string; content: string; kind?: KnowledgeKind },
): Promise<KnowledgeView> {
  const res = await apiFetch(base(projectId), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return handleResponse<KnowledgeView>(res);
}

export async function uploadKnowledgeFile(projectId: string, file: File): Promise<KnowledgeView> {
  const form = new FormData();
  form.append('file', file);
  // Kein Content-Type setzen: der Browser ergänzt die multipart-Grenze selbst.
  const res = await apiFetch(`${base(projectId)}/upload`, { method: 'POST', body: form });
  return handleResponse<KnowledgeView>(res);
}

export async function deleteKnowledge(projectId: string, id: string): Promise<void> {
  const res = await apiFetch(`${base(projectId)}/${id}`, { method: 'DELETE' });
  return handleResponse<void>(res);
}

export async function askProject(
  projectId: string,
  body: {
    question: string;
    specVersionId?: string;
    modelRef?: ModelRef;
  },
): Promise<AskResponse> {
  const res = await apiFetch(`/api/projects/${projectId}/ask`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return handleResponse<AskResponse>(res);
}
