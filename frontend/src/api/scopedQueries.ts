import { apiFetch } from './client';
import { toApiError } from './problem';

/**
 * GET mit Query-Parametern für projektbezogene Listen. Leere Parameter (undefined) werden weggelassen.
 * Fehler werden wie in den übrigen Hooks als ApiError geworfen.
 */
export async function getScoped<T>(path: string, query: Record<string, string | undefined>): Promise<T> {
  const params = new URLSearchParams();
  for (const [name, value] of Object.entries(query)) {
    if (value !== undefined) params.set(name, value);
  }
  const suffix = params.toString();
  const response = await apiFetch(suffix ? `${path}?${suffix}` : path);
  if (!response.ok) {
    let body: unknown = null;
    try {
      body = await response.json();
    } catch {
      body = null;
    }
    throw toApiError(response, body);
  }
  return (await response.json()) as T;
}
