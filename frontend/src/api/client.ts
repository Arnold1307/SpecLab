import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';
import { getPersonaId } from '@/app/PersonaProvider';
import { ApiError, toApiError } from './problem';

const persona: Middleware = {
  onRequest({ request }) {
    request.headers.set('X-Persona', getPersonaId());
    return request;
  },
};

export const api = createClient<paths>({ baseUrl: '' });
api.use(persona);

function validateResponse<T>(data: unknown): data is T {
  // Reject null and undefined
  if (data === null || data === undefined) return false;
  // Reject non-objects (strings, numbers, booleans, etc)
  if (typeof data !== 'object') return false;
  // At minimum, object must not be empty (could be stricter per type, but this catches many issues)
  if (Object.keys(data as object).length === 0 && !Array.isArray(data)) return false;

  return true;
}

export async function unwrap<T>(p: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const { data, error, response } = await p;
  if (!response.ok) throw toApiError(response, error);

  // Validate response is not null/undefined and has basic structure
  if (!validateResponse<T>(data)) {
    throw new ApiError(
      500,
      'Ungültiges API-Response',
      'Der Server hat eine ungültige Antwort gesendet. Das Problem wurde protokolliert.',
    );
  }

  return data;
}
