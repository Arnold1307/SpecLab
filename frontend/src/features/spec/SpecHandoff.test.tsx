import { describe, it, expect, vi, afterEach, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { SpecHandoff } from './SpecHandoff';

function mount(factoryExport: boolean) {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <SpecHandoff specId="v1" versionNo={2} ticketKey="PROJ-7" factoryExport={factoryExport} />
  </QueryClientProvider>);
}

const HASH = 'sha256:' + 'a'.repeat(64);

describe('SpecHandoff – factory-spec/v1', () => {
  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:test');
    URL.revokeObjectURL = vi.fn();
    // jsdom cannot navigate to a blob URL; the download itself is not under test here.
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('hides the factory export unless the version is approved', () => {
    mount(false);
    expect(screen.queryByText('Paket erzeugen')).not.toBeInTheDocument();
  });

  it('shows the checksum after a valid package was delivered', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('---\nformat: factory-spec/v1\n---\n', {
      status: 200, headers: { 'Content-Type': 'text/markdown', 'X-Factory-Spec-Hash': HASH },
    })));
    mount(true);
    await userEvent.click(screen.getByRole('button', { name: 'Paket erzeugen' }));
    expect(await screen.findByText(HASH)).toBeInTheDocument();
    expect(URL.createObjectURL).toHaveBeenCalled();
  });

  it('offers the commit trailer and the recorded approvals for the release evidence', async () => {
    const writeText = vi.fn(async () => {});
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = input instanceof Request ? input.url : String(input);
      return url.endsWith('/review')
        ? new Response(JSON.stringify({ approvals: [
          { personaName: 'Petra', role: 'RE', verdict: 'CHANGES_REQUESTED', at: '2026-12-20T09:00:00Z' },
          { personaName: 'Tom', role: 'DEV', verdict: 'APPROVED', at: '2026-12-21T09:00:00Z' },
        ] }), { status: 200, headers: { 'Content-Type': 'application/json' } })
        : new Response('---\nformat: factory-spec/v1\n---\n', {
          status: 200, headers: { 'Content-Type': 'text/markdown', 'X-Factory-Spec-Hash': HASH },
        });
    }));
    mount(true);
    const user = userEvent.setup();
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } });
    await user.click(screen.getByRole('button', { name: 'Paket erzeugen' }));
    expect(await screen.findByText('Spec-Ref: PROJ-7')).toBeInTheDocument();

    await user.click(await screen.findByRole('button', { name: 'Freigaben kopieren' }));
    // Only approvals count, never a request for changes.
    expect(JSON.parse((writeText.mock.calls as unknown as string[][])[0][0])).toEqual([
      { ref: 'PROJ-7', version: 2, by: 'Tom', at: '2026-12-21T09:00:00Z' },
    ]);
    expect(await screen.findByRole('button', { name: 'Kopiert' })).toBeInTheDocument();
  });

  it('says so when no approval was recorded instead of offering an empty list', async () => {
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = input instanceof Request ? input.url : String(input);
      return url.endsWith('/review')
        ? new Response(JSON.stringify({ approvals: [] }), { status: 200, headers: { 'Content-Type': 'application/json' } })
        : new Response('x', { status: 200, headers: { 'X-Factory-Spec-Hash': HASH } });
    }));
    mount(true);
    await userEvent.click(screen.getByRole('button', { name: 'Paket erzeugen' }));
    expect(await screen.findByText(/keine Freigabe einer Person erfasst/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Freigaben kopieren' })).not.toBeInTheDocument();
  });

  it('lists validation errors and delivers nothing on 422', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
      title: 'Paket ungültig', detail: 'abgelehnt',
      errors: [{ path: '/requirements/0/title', message: 'Pflichtfeld fehlt.' }],
    }), { status: 422, headers: { 'Content-Type': 'application/problem+json' } })));
    mount(true);
    await userEvent.click(screen.getByRole('button', { name: 'Paket erzeugen' }));
    expect(await screen.findByText(/\/requirements\/0\/title/)).toBeInTheDocument();
    expect(screen.getByText(/Pflichtfeld fehlt/)).toBeInTheDocument();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });

  it('explains when no validator is configured (503)', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
      title: 'Validator nicht eingerichtet', detail: 'Der Validator ist nicht eingerichtet.',
    }), { status: 503, headers: { 'Content-Type': 'application/problem+json' } })));
    mount(true);
    await userEvent.click(screen.getByRole('button', { name: 'Paket erzeugen' }));
    await waitFor(() => expect(screen.getByText('Der Validator ist nicht eingerichtet.')).toBeInTheDocument());
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });
});
