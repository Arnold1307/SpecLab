import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { UNAUTHORIZED_EVENT, api, apiFetch } from '@/api/client';
import { workflowApi } from '@/api/workflowApi';
import { PersonaProvider } from '@/app/PersonaProvider';
import { AppLayout } from '@/app/AppLayout';

const ME = { personaId: 'lena', username: 'lena', admin: false };
const PERSONAS = [{ id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' }];

type Handler = (
  url: string,
  init: RequestInit | undefined,
  req: Request | undefined,
) => Response | Promise<Response> | undefined;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });
}

/** Records every request (also openapi-fetch's Request objects) with its effective headers. */
function stubFetch(handler: Handler) {
  const calls: { url: string; method: string; headers: Headers }[] = [];
  const fn = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const req = input instanceof Request ? input : undefined;
    const url = req ? new URL(req.url).pathname + new URL(req.url).search : String(input);
    const headers = new Headers(req ? req.headers : init?.headers);
    const method = (req?.method ?? init?.method ?? 'GET').toUpperCase();
    calls.push({ url, method, headers });
    return handler(url, init, req) ?? json({ title: 'nicht gemockt' }, 404);
  });
  vi.stubGlobal('fetch', fn);
  return calls;
}

function setCookie(value: string) {
  document.cookie = value;
}

function renderApp(
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } }),
  protectedContent: ReactNode = <p>Geschützter Inhalt</p>,
) {
  return render(
    <QueryClientProvider client={client}>
      <PersonaProvider>
        <MemoryRouter>
          <Routes>
            <Route element={<AppLayout />}>
              <Route path="/" element={protectedContent} />
            </Route>
          </Routes>
        </MemoryRouter>
      </PersonaProvider>
    </QueryClientProvider>,
  );
}

beforeAll(() => {
  // sonner's Toaster (in AppLayout) asks for the colour scheme; jsdom has no matchMedia.
  window.matchMedia ??= ((query: string) => ({
    matches: false, media: query, onchange: null,
    addListener: () => {}, removeListener: () => {}, addEventListener: () => {}, removeEventListener: () => {},
    dispatchEvent: () => false,
  })) as typeof window.matchMedia;
});

beforeEach(() => {
  setCookie('XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/');
});

afterEach(() => {
  vi.unstubAllGlobals();
});

test('client sends no X-Persona header and includes XSRF token on POST', async () => {
  setCookie('XSRF-TOKEN=tok-123; path=/');
  const calls = stubFetch(() => json({ key: 'PROJ-1' }));

  await api.GET('/api/personas');
  await api.POST('/api/features/{featureId}/workflow/resubmit', { params: { path: { featureId: 'PROJ-1' } } });
  await workflowApi.getTemplates();
  await workflowApi.resubmitWorkflow('PROJ-1');

  expect(calls).toHaveLength(4);
  for (const c of calls) expect(c.headers.has('X-Persona')).toBe(false);
  expect(calls[0].headers.has('X-XSRF-TOKEN')).toBe(false);
  expect(calls[1].headers.get('X-XSRF-TOKEN')).toBe('tok-123');
  expect(calls[2].headers.has('X-XSRF-TOKEN')).toBe(false);
  expect(calls[3].headers.get('X-XSRF-TOKEN')).toBe('tok-123');
});

test('pending approvals are requested without personaId', async () => {
  const calls = stubFetch(() => json([]));
  await workflowApi.getPendingApprovals();
  expect(calls[0].url).toBe('/api/workflows/approvals/pending');
});

test('nothing protected renders before /api/auth/me resolves', async () => {
  let resolveMe: (r: Response) => void = () => {};
  stubFetch((url) => {
    if (url === '/api/auth/me') return undefined;
    return url === '/api/personas' ? json(PERSONAS) : undefined;
  });
  (fetch as unknown as ReturnType<typeof vi.fn>).mockImplementationOnce(
    () => new Promise<Response>((r) => { resolveMe = r; }),
  );
  renderApp();
  expect(screen.getByText('Anmeldung wird geprüft …')).toBeInTheDocument();
  expect(screen.queryByText('Geschützter Inhalt')).not.toBeInTheDocument();
  resolveMe(json(ME));
  await screen.findByText('Geschützter Inhalt');
});

test('401 from /api/features shows login page', async () => {
  let loggedIn = true;
  stubFetch((url) => {
    if (url === '/api/auth/me') return loggedIn ? json(ME) : json({ title: 'Nicht angemeldet' }, 401);
    if (url === '/api/auth/status') return json({ accountsExist: true });
    if (url === '/api/personas') return json(PERSONAS);
    if (url.startsWith('/api/features')) return json({ title: 'Unauthorized' }, 401);
    return undefined;
  });
  renderApp();
  await screen.findByText('Geschützter Inhalt');

  loggedIn = false; // Session ist serverseitig abgelaufen
  await api.GET('/api/features/{featureId}/workflow', { params: { path: { featureId: 'PROJ-1' } } });

  await screen.findByLabelText('Benutzername');
  expect(screen.getByLabelText('Passwort')).toBeInTheDocument();
  expect(screen.queryByText('Geschützter Inhalt')).not.toBeInTheDocument();
});

test('wrong password shows generic error', async () => {
  setCookie('XSRF-TOKEN=tok-login; path=/');
  const calls = stubFetch((url) => {
    if (url === '/api/auth/me') return json({ title: 'Nicht angemeldet' }, 401);
    if (url === '/api/auth/status') return json({ accountsExist: true });
    if (url === '/api/auth/login') {
      return json({ title: 'Anmeldung fehlgeschlagen', detail: 'Benutzername oder Passwort ist falsch.', status: 401 }, 401);
    }
    return undefined;
  });
  renderApp();
  const user = userEvent.setup();
  await user.type(await screen.findByLabelText('Benutzername'), 'lena');
  await user.type(screen.getByLabelText('Passwort'), 'falsch');
  await user.click(screen.getByRole('button', { name: 'Anmelden' }));

  const alert = await screen.findByRole('alert');
  expect(alert).toHaveTextContent('Anmeldung fehlgeschlagen');
  expect(alert).toHaveTextContent('Benutzername oder Passwort ist falsch.');
  const login = calls.find((c) => c.url === '/api/auth/login');
  expect(login?.method).toBe('POST');
  expect(login?.headers.get('X-XSRF-TOKEN')).toBe('tok-login');
  expect(screen.queryByText('Geschützter Inhalt')).not.toBeInTheDocument();
});

test('successful login renders the protected content', async () => {
  let loggedIn = false;
  stubFetch((url) => {
    if (url === '/api/auth/me') return loggedIn ? json(ME) : json({ title: 'Nicht angemeldet' }, 401);
    if (url === '/api/auth/status') return json({ accountsExist: true });
    if (url === '/api/auth/login') { loggedIn = true; return json(ME); }
    if (url === '/api/personas') return json(PERSONAS);
    return undefined;
  });
  renderApp();
  const user = userEvent.setup();
  await user.type(await screen.findByLabelText('Benutzername'), 'lena');
  await user.type(screen.getByLabelText('Passwort'), 'richtig');
  await user.click(screen.getByRole('button', { name: 'Anmelden' }));
  await screen.findByText('Geschützter Inhalt');
});

test('login page says when no accounts exist yet', async () => {
  stubFetch((url) => {
    if (url === '/api/auth/me') return json({ title: 'Nicht angemeldet' }, 401);
    if (url === '/api/auth/status') return json({ accountsExist: false });
    return undefined;
  });
  renderApp();
  await screen.findByText(/Noch keine Konten angelegt/);
});

test('persona select is gone from the header; logout returns to the login page', async () => {
  setCookie('XSRF-TOKEN=tok-out; path=/');
  let loggedIn = true;
  const calls = stubFetch((url) => {
    if (url === '/api/auth/me') return loggedIn ? json(ME) : json({ title: 'Nicht angemeldet' }, 401);
    if (url === '/api/auth/status') return json({ accountsExist: true });
    if (url === '/api/auth/logout') { loggedIn = false; return new Response(null, { status: 204 }); }
    if (url === '/api/personas') return json(PERSONAS);
    return undefined;
  });
  renderApp();
  await screen.findByText('Geschützter Inhalt');
  expect(screen.queryByRole('combobox', { name: /Person/ })).not.toBeInTheDocument();
  expect(screen.queryByText('Ich bin')).not.toBeInTheDocument();

  await userEvent.setup().click(screen.getByRole('button', { name: 'Abmelden' }));
  await screen.findByLabelText('Benutzername');
  const logout = calls.find((c) => c.url === '/api/auth/logout');
  expect(logout?.method).toBe('POST');
  expect(logout?.headers.get('X-XSRF-TOKEN')).toBe('tok-out');
});

/** Protected view whose data belongs to the signed-in user. */
function Secret() {
  const { data } = useQuery({
    queryKey: ['secret'],
    queryFn: async () => ((await (await fetch('/api/secret')).json()) as { owner: string }).owner,
  });
  return <p>{data ?? 'lädt …'}</p>;
}

test('session expiry clears the query cache; the next user never sees cached data', async () => {
  let current: 'A' | 'B' | null = 'A';
  stubFetch((url) => {
    if (url === '/api/auth/me') {
      return current
        ? json({ personaId: current, username: current, admin: false })
        : json({ title: 'Nicht angemeldet' }, 401);
    }
    if (url === '/api/auth/status') return json({ accountsExist: true });
    if (url === '/api/auth/login') { current = 'B'; return json({ personaId: 'B', username: 'B', admin: false }); }
    if (url === '/api/personas') return json(PERSONAS);
    if (url === '/api/secret') {
      // B's own data never arrives in this test, so anything shown for B must come from the cache.
      return current === 'A' ? json({ owner: 'Daten von A' }) : new Promise<Response>(() => {});
    }
    return undefined;
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  renderApp(client, <Secret />);
  await screen.findByText('Daten von A');

  current = null; // Session ist serverseitig abgelaufen
  act(() => { window.dispatchEvent(new Event(UNAUTHORIZED_EVENT)); });
  await screen.findByLabelText('Benutzername');
  expect(client.getQueryCache().getAll()).toHaveLength(0);

  client.setQueryData(['left-over'], 'vom Login-Bildschirm');
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Benutzername'), 'B');
  await user.type(screen.getByLabelText('Passwort'), 'richtig');
  await user.click(screen.getByRole('button', { name: 'Anmelden' }));

  await screen.findByText('lädt …');
  expect(screen.queryByText('Daten von A')).not.toBeInTheDocument();
  expect(client.getQueryData(['left-over'])).toBeUndefined();
});

test('failed logout keeps the session and shows an error', async () => {
  let failure: 'status' | 'network' = 'status';
  stubFetch((url) => {
    if (url === '/api/auth/me') return json(ME);
    if (url === '/api/personas') return json(PERSONAS);
    if (url === '/api/auth/logout') {
      if (failure === 'network') throw new TypeError('Failed to fetch');
      return json({ title: 'Interner Fehler' }, 500);
    }
    return undefined;
  });
  renderApp();
  await screen.findByText('Geschützter Inhalt');
  const user = userEvent.setup();

  await user.click(screen.getByRole('button', { name: 'Abmelden' }));
  expect(await screen.findByText('Abmelden fehlgeschlagen. Bitte erneut versuchen.')).toHaveAttribute('role', 'alert');
  expect(screen.getByText('Geschützter Inhalt')).toBeInTheDocument();
  expect(screen.queryByLabelText('Benutzername')).not.toBeInTheDocument();

  failure = 'network';
  await user.click(screen.getByRole('button', { name: 'Abmelden' }));
  expect(await screen.findByText('Abmelden fehlgeschlagen. Bitte erneut versuchen.')).toHaveAttribute('role', 'alert');
  expect(screen.getByText('Geschützter Inhalt')).toBeInTheDocument();
  expect(screen.queryByLabelText('Benutzername')).not.toBeInTheDocument();
});

test('a malformed XSRF cookie does not break unsafe requests', async () => {
  setCookie('XSRF-TOKEN=%E0%A4%A; path=/');
  const calls = stubFetch(() => json({ ok: true }));
  await expect(apiFetch('/api/features/PROJ-1/workflow/resubmit', { method: 'POST' })).resolves.toBeInstanceOf(Response);
  await api.POST('/api/features/{featureId}/workflow/resubmit', { params: { path: { featureId: 'PROJ-1' } } });
  expect(calls).toHaveLength(2);
  for (const c of calls) expect(c.headers.get('X-XSRF-TOKEN')).toBe('%E0%A4%A');
});

test('a 401 on /api/personas does not loop through /api/auth/me', async () => {
  const calls = stubFetch((url) => {
    if (url === '/api/auth/me') return json(ME);
    if (url === '/api/personas') return json({ title: 'Unauthorized' }, 401);
    return undefined;
  });
  renderApp();
  await screen.findByText('Geschützter Inhalt');
  await waitFor(() => expect(calls.some((c) => c.url === '/api/personas')).toBe(true));
  await act(async () => { await new Promise((r) => setTimeout(r, 50)); });
  expect(calls.filter((c) => c.url === '/api/auth/me')).toHaveLength(1);
});
