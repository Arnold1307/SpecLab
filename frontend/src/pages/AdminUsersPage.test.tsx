import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AdminUsersPage from './AdminUsersPage';

vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: true }) }));

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

describe('AdminUsersPage', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('offers a retry when the account list cannot be loaded and shows the list afterwards', async () => {
    let usersCalls = 0;
    const fetchMock = vi.fn(async (input: Request | string) => {
      const url = input instanceof Request ? input.url : String(input);
      if (!url.includes('/api/admin/users')) return json([]);
      usersCalls += 1;
      return usersCalls === 1
        ? json({ title: 'Serverfehler', detail: 'Konten sind gerade nicht erreichbar.' }, 503)
        : json([{ id: 'a1', username: 'lena', admin: false, enabled: true, personaId: 'lena' }]);
    });
    vi.stubGlobal('fetch', fetchMock);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });

    render(<QueryClientProvider client={client}><AdminUsersPage /></QueryClientProvider>);

    expect(await screen.findByText('Konten sind gerade nicht erreichbar.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
    expect(await screen.findByText('lena')).toBeInTheDocument();
  });
});
