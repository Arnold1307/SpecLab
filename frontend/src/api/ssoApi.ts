import { apiFetch } from './client';
import { ApiError } from './problem';
import type { SsoStatusResponse } from './types';

export async function getSsoStatus(): Promise<SsoStatusResponse> {
  const res = await apiFetch('/api/auth/sso/providers');
  if (!res.ok) {
    let errBody: any;
    try {
      errBody = await res.json();
    } catch {
      // not JSON
    }
    throw new ApiError(
      res.status,
      errBody?.title ?? 'API-Fehler',
      errBody?.detail ?? `Anfrage fehlgeschlagen (${res.status})`,
      errBody?.code,
    );
  }
  return res.json() as Promise<SsoStatusResponse>;
}
