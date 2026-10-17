import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { api } from '@/api/client';
import { workflowApi } from '@/api/workflowApi';
import { PersonaProvider } from '@/app/PersonaProvider';
import { AppLayout } from '@/app/AppLayout';

const ME = { personaId: 'lena', username: 'lena', admin: false };
const PERSONAS = [{ id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' }];

type Handler = (url: string, init: RequestInit | undefined, req: Request | undefined) => Response | undefined;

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

function renderApp() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <PersonaProvider>
        <MemoryRouter>
          <Routes>
            <Route element={<AppLayout />}>
              <Route path="/" element={<p>Geschützter Inhalt</p>} />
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
