import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';
import { getPersonaId } from '@/app/PersonaProvider';
import { toApiError } from './problem';

const persona: Middleware = {
  onRequest({ request }) {
    request.headers.set('X-Persona', getPersonaId());
    return request;
  },
};

export const api = createClient<paths>({ baseUrl: '' });
api.use(persona);

export async function unwrap<T>(p: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const { data, error, response } = await p;
  if (!response.ok) throw toApiError(response, error);
  return data as T;
}
