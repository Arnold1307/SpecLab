import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import AdminSettingsPage from './AdminSettingsPage';

const personaState = vi.hoisted(() => ({ admin: true }));
vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: personaState.admin }) }));

const settings = [
  { key: 'ai.base-url', present: false, secret: false, maskedValue: null },
  { key: 'ai.api-key', present: true, secret: true, maskedValue: 'gesetzt' },
  { key: 'ai.model', present: true, secret: false, maskedValue: 'qwen3.8-max' },
  { key: 'jira.api-token', present: false, secret: true, maskedValue: null },
];

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

describe('AdminSettingsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    personaState.admin = true;
  });

  it('shows a hint and sends no request for non-admin users', () => {
    personaState.admin = false;
    const fetchMock = vi.fn(async () => json(settings));
    vi.stubGlobal('fetch', fetchMock);

    render(<AdminSettingsPage />);

    expect(screen.getByText(/nur administratoren/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows plain values and reports secrets only as set or not set', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(settings)));

    render(<AdminSettingsPage />);

    expect(await screen.findByText('qwen3.8-max')).toBeInTheDocument();
    expect(screen.getByText('gesetzt')).toBeInTheDocument();
    expect(screen.getByText('nicht gesetzt')).toBeInTheDocument();
  });

  it('offers a retry after a failed load and shows the settings once it succeeds', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(null, { status: 500 }))
      .mockResolvedValueOnce(json(settings));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(<AdminSettingsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Einstellungen konnten nicht geladen werden.');
    await user.click(screen.getByRole('button', { name: 'Erneut versuchen' }));

    expect(await screen.findByText('qwen3.8-max')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('saves a changed value with a PUT to that setting', async () => {
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      if (init?.method === 'PUT') return new Response(null, { status: 204 });
      return json(settings);
    });
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(<AdminSettingsPage />);
    const row = (await screen.findByText('qwen3.8-max')).closest('form') as HTMLElement;
    await user.click(within(row).getByRole('button', { name: 'Ändern' }));
    const input = within(row).getByRole('textbox');
    await user.clear(input);
    await user.type(input, 'qwen-plus');
    await user.click(within(row).getByRole('button', { name: 'Speichern' }));

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(put?.[0]).toContain('/api/admin/settings/ai.model');
      expect(put?.[1]?.body).toBe(JSON.stringify({ value: 'qwen-plus' }));
    });
  });

  it('shows the server reason when a connection is rejected', async () => {
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      if (init?.method === 'PUT') {
        return json({ status: 400, title: 'Bad Request', detail: 'KI-Verbindung konnte nicht aufgebaut werden' }, 400);
      }
      return json(settings);
    });
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(<AdminSettingsPage />);
    const row = (await screen.findByText('qwen3.8-max')).closest('form') as HTMLElement;
    await user.click(within(row).getByRole('button', { name: 'Ändern' }));
    await user.type(within(row).getByRole('textbox'), 'x');
    await user.click(within(row).getByRole('button', { name: 'Speichern' }));

    expect(await within(row).findByRole('alert')).toHaveTextContent('KI-Verbindung konnte nicht aufgebaut werden');
  });
});
