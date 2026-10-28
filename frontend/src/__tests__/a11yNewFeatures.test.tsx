import { describe, it, vi, afterEach } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { expectNoA11yViolations } from './a11y';
import { CommandPalette } from '@/app/CommandPalette';
import SearchPage from '@/pages/SearchPage';
import { SpecComparePanel } from '@/features/spec/SpecComparePanel';
import { SubmitDialog } from '@/features/spec/SubmitDialog';

vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: true }) }));
vi.mock('@/app/projectContext', () => ({
  useProjectOptional: () => ({ activeProject: { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' } }),
}));

function json(body: unknown) {
  return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
}

function withClient(ui: React.ReactElement) {
  return (
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
}

describe('accessibility of the newer features', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('command palette has no serious violations when open', async () => {
    render(withClient(<CommandPalette />));
    act(() => {
      fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    });
    await screen.findByRole('dialog');
    await expectNoA11yViolations(document.body, 'CommandPalette');
  });

  it('search page has no serious violations with hits', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json([
      { type: 'SPEC', id: 's1', title: 'Payment-Retry', snippet: 'Ein [[Retry]] nach dem Fehler.', source: 'Spec PROJ-347', versionNo: 2, rank: 0.5 },
    ])));
    const { container } = render(withClient(<SearchPage />));
    fireEvent.change(screen.getByLabelText('Suchbegriff'), { target: { value: 'Retry' } });
    fireEvent.click(screen.getByRole('button', { name: 'Suchen' }));
    await screen.findByRole('link', { name: 'Payment-Retry' });
    await expectNoA11yViolations(container, 'SearchPage');
  });

  it('version comparison panel has no serious violations', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json({
      fromVersion: 2, toVersion: 1, purposeChanged: true, scopeChanged: false,
      addedRequirements: ['Logout'], removedRequirements: [], changedRequirements: [{ requirement: 'Login', fields: ['TEXT'], textChanges: [] }],
      addedAssumptions: [], removedAssumptions: [],
    })));
    const { container } = render(withClient(
      <SpecComparePanel specId="v2" versions={[{ id: 'v2', versionNo: 2 }, { id: 'v1', versionNo: 1 }]} />,
    ));
    await screen.findByText('Neue Anforderung: Logout');
    await expectNoA11yViolations(container, 'SpecComparePanel');
  });

  it('submit dialog with findings has no serious violations', async () => {
    render(
      <SubmitDialog
        open
        report={{ overall: 'YELLOW', checks: [{ code: 'ASSUMPTIONS', label: 'Annahmen', level: 'YELLOW', reason: '1 Annahme zu knapp.' }] } as never}
        openPoints={['Frage offen']}
        onCancel={() => {}}
        onConfirm={() => {}}
        busy={false}
      />,
    );
    await expectNoA11yViolations(document.body, 'SubmitDialog');
  });
});
