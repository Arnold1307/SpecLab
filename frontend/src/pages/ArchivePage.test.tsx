import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import ArchivePage from './ArchivePage';
import * as hooks from '@/api/hooks';

vi.mock('@/api/hooks', () => ({
  useWorkItems: vi.fn(),
  useSpec: vi.fn(),
  useChangelog: vi.fn(),
}));

const items = [
  { id: 'w1', key: 'FEAT-1', title: 'Login-Redesign', type: 'FEATURE', stage: 'ARCHIVED', updatedAt: '2026-12-20T10:00:00Z' },
  { id: 'w2', key: 'FEAT-2', title: 'Export als CSV', type: 'FEATURE', stage: 'DRAFT', updatedAt: '2026-12-21T10:00:00Z' },
];

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ArchivePage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('ArchivePage', () => {
  afterEach(() => vi.restoreAllMocks());

  it('lists only archived work items with their changelog', () => {
    vi.mocked(hooks.useWorkItems).mockReturnValue({ data: items, isPending: false, error: null, refetch: vi.fn() } as never);
    vi.mocked(hooks.useSpec).mockReturnValue({ data: { id: 'spec-1', versionNo: 3 }, error: null } as never);
    vi.mocked(hooks.useChangelog).mockReturnValue({
      data: [{ id: 'c1', entryTypeLabel: 'Freigegeben live', title: 'Freigegeben live', description: 'Go-live', changedAt: '2026-12-20T10:00:00Z', changedBy: null }],
      isPending: false,
    } as never);

    renderPage();

    expect(screen.getByRole('heading', { name: 'Archiv' })).toBeInTheDocument();
    expect(screen.getByText('Login-Redesign')).toBeInTheDocument();
    expect(screen.queryByText('Export als CSV')).not.toBeInTheDocument();
    expect(screen.getByText('Go-live')).toBeInTheDocument();
    expect(screen.getByText('Version v3')).toBeInTheDocument();
  });

  it('filters by key or title', async () => {
    vi.mocked(hooks.useWorkItems).mockReturnValue({
      data: [...items, { id: 'w3', key: 'FEAT-3', title: 'Zahlungen', stage: 'ARCHIVED', updatedAt: '2026-12-19T10:00:00Z' }],
      isPending: false, error: null, refetch: vi.fn(),
    } as never);
    vi.mocked(hooks.useSpec).mockReturnValue({ data: undefined, error: new Error('nope') } as never);
    vi.mocked(hooks.useChangelog).mockReturnValue({ data: [], isPending: false } as never);

    renderPage();
    expect(screen.getByText('2 archivierte Features')).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText(/Suchen nach/), 'zahl');
    expect(screen.getByText('Zahlungen')).toBeInTheDocument();
    expect(screen.queryByText('Login-Redesign')).not.toBeInTheDocument();
  });

  it('shows an empty state when nothing is archived', () => {
    vi.mocked(hooks.useWorkItems).mockReturnValue({ data: [items[1]], isPending: false, error: null, refetch: vi.fn() } as never);
    renderPage();
    expect(screen.getByText('Noch nichts archiviert')).toBeInTheDocument();
  });
});
