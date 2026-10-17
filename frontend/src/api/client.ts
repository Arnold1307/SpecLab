import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';
import { ApiError, toApiError } from './problem';

/** Fired on a 401 from a non-auth API call; PersonaProvider then re-checks /api/auth/me. */
export const UNAUTHORIZED_EVENT = 'speclab:unauthorized';

const UNSAFE_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

/** Value of the readable XSRF-TOKEN cookie set by /api/auth/status and /api/auth/me. */
export function readXsrfToken(): string | null {
  const entry = document.cookie.split(';').map((c) => c.trim()).find((c) => c.startsWith('XSRF-TOKEN='));
  const value = entry?.slice('XSRF-TOKEN='.length);
  if (!value) return null;
  try {
    return decodeURIComponent(value);
  } catch {
    return value; // malformed escape sequence: send it as is rather than break every unsafe request
  }
}

/** Adds X-XSRF-TOKEN for state-changing methods (Spring Security SPA CSRF pattern). */
export function applyXsrf(headers: Headers, method: string = 'GET'): Headers {
  if (UNSAFE_METHODS.has(method.toUpperCase())) {
    const token = readXsrfToken();
    if (token) headers.set('X-XSRF-TOKEN', token);
  }
  return headers;
}

/** Reports an expired or missing session; /api/auth/* answers its own 401s and is left alone. */
export function reportUnauthorized(url: string, status: number): void {
  if (status !== 401) return;
  const path = new URL(url, window.location.origin).pathname;
  if (!path.startsWith('/api/auth/')) window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
}

/** fetch with XSRF header and 401 reporting, for hand-written API helpers. */
export async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = applyXsrf(new Headers(init.headers), init.method);
  const response = await fetch(path, { ...init, headers });
  reportUnauthorized(path, response.status);
  return response;
}

const session: Middleware = {
  onRequest({ request }) {
    applyXsrf(request.headers, request.method);
    return request;
  },
  onResponse({ request, response }) {
    reportUnauthorized(request.url, response.status);
    return response;
  },
};

// Absolute same-origin base URL, so Request objects also parse outside the browser (tests).
// fetch is resolved per call, so a stubbed global fetch is picked up.
export const api = createClient<paths>({
  baseUrl: typeof window === 'undefined' ? '' : window.location.origin,
  fetch: (request) => globalThis.fetch(request),
});
api.use(session);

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
