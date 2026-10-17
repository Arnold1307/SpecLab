import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { PersonaProvider } from '@/app/PersonaProvider';
import { Sidebar } from '@/app/Sidebar';
import AdminUsersPage from '@/pages/AdminUsersPage';

const PERSONAS = [{ id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' }, { id: 'tom', name: 'Tom', role: 'DEV', avatarColor: '#111111' }];
const USERS = [{ id: '11111111-1111-1111-1111-111111111111', username: 'lena', personaId: 'lena', admin: true, enabled: true }];

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status, headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });
}

function stub(admin: boolean, extra?: (url: string, method: string) => Response | undefined) {
  const urls: string[] = [];
  vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
    const req = input instanceof Request ? input : undefined;
    const url = req ? new URL(req.url).pathname : String(input);
    const method = (req?.method ?? 'GET').toUpperCase();
    urls.push(`${method} ${url}`);
    if (url === '/api/auth/me') return json({ personaId: 'lena', username: 'lena', admin });
    if (url === '/api/personas') return json(PERSONAS);
    if (url === '/api/admin/users' && method === 'GET') return json(USERS);
    return extra?.(url, method) ?? json({ title: 'nicht gemockt' }, 404);
  }));
  return urls;
}

function renderWith(ui: ReactNode) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <PersonaProvider><MemoryRouter>{ui}</MemoryRouter></PersonaProvider>
    </QueryClientProvider>,
  );
}

afterEach(() => vi.unstubAllGlobals());

test('Nicht-Admin sieht Keine Berechtigung und ruft die Admin-API nicht auf', async () => {
  const urls = stub(false);
  renderWith(<AdminUsersPage />);
  await waitFor(() => expect(urls).toContain('GET /api/auth/me'));
  expect(await screen.findByText('Keine Berechtigung')).toBeInTheDocument();
  expect(urls.some((u) => u.includes('/api/admin'))).toBe(false);
});

test('Admin sieht die Kontenliste', async () => {
  stub(true);
  renderWith(<AdminUsersPage />);
  expect(await screen.findByRole('button', { name: /Deaktivieren: lena/ })).toBeInTheDocument();
  expect(screen.getByLabelText('Benutzername')).toBeInTheDocument();
});

test('Doppelter Benutzername zeigt die 409-Meldung inline', async () => {
  stub(true, (url, method) =>
    url === '/api/admin/users' && method === 'POST'
      ? json({ title: 'Konflikt', detail: 'Benutzername ist bereits vergeben.' }, 409) : undefined);
  renderWith(<AdminUsersPage />);
  const user = userEvent.setup();
  await screen.findByRole('button', { name: /Deaktivieren: lena/ });
  await screen.findByRole('option', { name: 'Tom' });
  await user.type(screen.getByLabelText('Benutzername'), 'lena');
  await user.type(screen.getByLabelText(/Passwort/), 'langespasswort1');
  await user.selectOptions(screen.getByLabelText('Persona'), 'tom');
  await user.click(screen.getByRole('button', { name: 'Konto anlegen' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Benutzername ist bereits vergeben.');
});

test('Sidebar-Link Konten nur fuer Admins', async () => {
  stub(false);
  const { unmount } = renderWith(<Sidebar approvals={0} />);
  expect(screen.getByRole('link', { name: 'Board' })).toBeInTheDocument();
  await new Promise((r) => setTimeout(r, 50));
  expect(screen.queryByRole('link', { name: 'Konten' })).not.toBeInTheDocument();
  unmount();
  stub(true);
  renderWith(<Sidebar approvals={0} />);
  expect(await screen.findByRole('link', { name: 'Konten' })).toHaveAttribute('href', '/admin/users');
});
