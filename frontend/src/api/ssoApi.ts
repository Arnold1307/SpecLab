import { apiFetch } from './client';
import { ApiError } from './problem';
import type { ProblemBody } from './problem';
import type { SsoStatusResponse } from './types';

export async function getSsoStatus(): Promise<SsoStatusResponse> {
  const res = await apiFetch('/api/auth/sso/providers');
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
  return res.json() as Promise<SsoStatusResponse>;
}
