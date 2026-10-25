import { render, screen, waitFor } from '@testing-library/react';
import { PersonaProvider } from './PersonaProvider';
import { usePersona } from '@/app/personaContext';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';

const personas = [
  { id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' },
  { id: 'tom', name: 'Tom', role: 'DEV', avatarColor: '#0891b2' },
];

function Show() {
  const { status, personaId, username, admin, persona } = usePersona();
  return <p>{status}: {personaId || '-'} / {username || '-'} / {admin ? 'admin' : 'user'} / {persona?.name ?? '-'}</p>;
}

function stub(me: Response) {
  const fn = vi.fn(async (input: RequestInfo | URL) => {
    const url = String(input);
    if (url === '/api/auth/me') return me;
    if (url === '/api/personas') return new Response(JSON.stringify(personas), { status: 200 });
    return new Response(null, { status: 404 });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

afterEach(() => vi.unstubAllGlobals());

test('übernimmt die Person aus der Sitzung (/api/auth/me)', async () => {
  stub(new Response(JSON.stringify({ personaId: 'tom', username: 'tom', admin: true }), { status: 200 }));
  render(<QueryClientProvider client={new QueryClient()}><PersonaProvider><Show /></PersonaProvider></QueryClientProvider>);
  await waitFor(() => expect(screen.getByText('authenticated: tom / tom / admin / Tom')).toBeInTheDocument());
});

test('ist ohne Sitzung abgemeldet und fällt nicht auf Lena zurück', async () => {
  const fetchMock = stub(new Response(JSON.stringify({ title: 'Nicht angemeldet' }), { status: 401 }));
  render(<QueryClientProvider client={new QueryClient()}><PersonaProvider><Show /></PersonaProvider></QueryClientProvider>);
  await waitFor(() => expect(screen.getByText('anonymous: - / - / user / -')).toBeInTheDocument());
  expect(fetchMock).not.toHaveBeenCalledWith('/api/personas', expect.anything());
});

test('ignoriert eine im localStorage gespeicherte Person', async () => {
  localStorage.setItem('speclab.persona', 'tom');
  stub(new Response(JSON.stringify({ personaId: 'lena', username: 'lena', admin: false }), { status: 200 }));
  render(<QueryClientProvider client={new QueryClient()}><PersonaProvider><Show /></PersonaProvider></QueryClientProvider>);
  await waitFor(() => expect(screen.getByText('authenticated: lena / lena / user / Lena')).toBeInTheDocument());
  localStorage.clear();
});
