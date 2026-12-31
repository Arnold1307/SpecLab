import { apiFetch } from './client';
import { ApiError } from './problem';
import type { ProblemBody } from './problem';
import type { ApiTokenView, CreatedApiTokenView } from './types';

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

export async function listTokens(): Promise<ApiTokenView[]> {
  const res = await apiFetch('/api/tokens');
  return handleResponse<ApiTokenView[]>(res);
}

export async function createToken(body: {
  name: string;
  projectId?: string;
  scopes: string[];
  expiresInDays?: number;
}): Promise<CreatedApiTokenView> {
  const res = await apiFetch('/api/tokens', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return handleResponse<CreatedApiTokenView>(res);
}

export async function revokeToken(id: string): Promise<void> {
  const res = await apiFetch(`/api/tokens/${id}`, {
    method: 'DELETE',
  });
  return handleResponse<void>(res);
}
