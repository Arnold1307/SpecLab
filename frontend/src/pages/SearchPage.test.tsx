import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import SearchPage, { Highlighted } from './SearchPage';

vi.mock('@/app/projectContext', () => ({
  useProjectOptional: () => ({ activeProject: { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' } }),
}));

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function renderPage() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><SearchPage /></MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Highlighted', () => {
  it('renders the [[ ]] markers as marks and never as raw HTML', () => {
    const { container } = render(<Highlighted text="Die [[Zahlung]] <b>fett</b>" />);
    expect(container.querySelector('mark')).toHaveTextContent('Zahlung');
    expect(container.textContent).toContain('<b>fett</b>');
    expect(container.querySelector('b')).toBeNull();
  });
});

describe('SearchPage', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('searches the active project and links each hit to its source', async () => {
    const fetchMock = vi.fn(async () => json([
      { type: 'KNOWLEDGE', id: 'k1', title: 'Zahlungsabwicklung', snippet: 'Zahlungen werden [[wiederholt]].', source: 'GLOSSARY', rank: 0.9 },
      { type: 'SPEC', id: 's1', title: 'Payment-Retry', snippet: 'Ein [[Retry]] nach dem Fehler.', source: 'Spec PROJ-347', versionNo: 2, rank: 0.5 },
    ]));
    vi.stubGlobal('fetch', fetchMock);
    renderPage();

    await userEvent.type(screen.getByLabelText('Suchbegriff'), 'Retry');
    await userEvent.click(screen.getByRole('button', { name: 'Suchen' }));

    expect(await screen.findByRole('link', { name: 'Payment-Retry' })).toHaveAttribute('href', '/items/PROJ-347/spec');
    expect(screen.getByRole('link', { name: 'Zahlungsabwicklung' })).toHaveAttribute('href', '/wissen');
    expect(screen.getByText(/Version 2/)).toBeInTheDocument();
    expect(String((fetchMock.mock.calls[0] as unknown[])[0])).toContain('/api/projects/proj-1/search?q=Retry');
  });

  it('supports filtering by type', async () => {
    const fetchMock = vi.fn(async (url: string) => {
      if (url.includes('type=SPEC')) {
        return json([
          { type: 'SPEC', id: 's1', title: 'Payment-Retry', snippet: 'Ein [[Retry]].', source: 'Spec PROJ-347', versionNo: 1, rank: 0.8 },
        ]);
      }
      return json([]);
    });
    vi.stubGlobal('fetch', fetchMock);
    renderPage();

    await userEvent.type(screen.getByLabelText('Suchbegriff'), 'Retry');
    await userEvent.click(screen.getByRole('button', { name: 'Suchen' }));

    expect(await screen.findByRole('button', { name: 'Specs' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Specs' }));

    expect(await screen.findByRole('link', { name: 'Payment-Retry' })).toBeInTheDocument();
    const urls = fetchMock.mock.calls.map((c) => String(c[0]));
    expect(urls.some((u) => u.includes('type=SPEC'))).toBe(true);
  });

  it('does not search for a single character', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    renderPage();

    await userEvent.type(screen.getByLabelText('Suchbegriff'), 'Z');
    expect(screen.getByRole('button', { name: 'Suchen' })).toBeDisabled();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows an empty state when nothing matches', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json([])));
    renderPage();

    await userEvent.type(screen.getByLabelText('Suchbegriff'), 'Nichts');
    await userEvent.click(screen.getByRole('button', { name: 'Suchen' }));

    expect(await screen.findByText(/Keine Treffer/)).toBeInTheDocument();
  });
});
