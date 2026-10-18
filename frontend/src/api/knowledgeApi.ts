import { apiFetch } from './client';
import { toApiError } from './problem';

export type KnowledgeStatus = 'NEW' | 'CURRENT' | 'OUTDATED';

/** Dokument der Repository-Liste ohne Inhalt. */
export type KnowledgeEntry = {
  path: string;
  title: string;
  contentHash: string;
  status: KnowledgeStatus;
};

/** Vollständiges Dokument aus dem Repository. */
export type KnowledgeContent = KnowledgeEntry & { contentMd: string };

async function checked(path: string, init?: RequestInit) {
  const response = await apiFetch(path, init);
  if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
  return response;
}

export async function listKnowledgeDocuments(): Promise<KnowledgeEntry[]> {
  return (await checked('/api/knowledge/documents')).json();
}

export async function getKnowledgeDocument(path: string): Promise<KnowledgeContent> {
  const search = new URLSearchParams({ path });
  return (await checked(`/api/knowledge/documents/content?${search}`)).json();
}

export async function importKnowledgeDocuments(paths: string[]): Promise<KnowledgeEntry[]> {
  return (await checked('/api/knowledge/documents/import', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ paths }),
  })).json();
}
