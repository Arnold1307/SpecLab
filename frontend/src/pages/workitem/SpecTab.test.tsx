import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import SpecTab from './SpecTab';

const submit = vi.fn(async () => ({}));
let spec: Record<string, unknown>;
let quality: Record<string, unknown>;

vi.mock('./WorkItemLayout', () => ({ useItemContext: () => ({ item: { key: 'PROJ-347', stage: 'DRAFT' } }) }));
vi.mock('@/features/spec/DependencyEditor', () => ({ DependencyEditor: () => null }));
vi.mock('@/api/useEventStream', () => ({ useEventStream: () => ({ run: vi.fn(), status: null, running: false, error: null }) }));
vi.mock('@/api/hooks', () => ({
  useSpec: () => ({ data: spec, isLoading: false, error: null }),
  useSpecVersion: () => ({ data: undefined }),
  useSpecFiles: () => ({ data: [{ path: 'openspec/changes/x/proposal.md', content: '## Why' }] }),
  useQuality: () => ({ data: quality }),
  useReview: () => ({ data: undefined }),
  useScenarioSave: () => ({ mutateAsync: vi.fn() }),
  useScenarioDelete: () => ({ mutateAsync: vi.fn() }),
  useTaskSave: () => ({ mutateAsync: vi.fn() }),
  useTaskDelete: () => ({ mutateAsync: vi.fn() }),
  useSubmitSpec: () => ({ mutateAsync: submit, isPending: false, error: null }),
}));

beforeEach(() => {
  submit.mockClear();
  spec = {
    id: 'v1',
    workItemKey: 'PROJ-347',
    versionNo: 1,
    status: 'DRAFT',
    why: 'Weil',
    what: 'Was',
    designMd: '- Ansatz',
    outdated: false,
    changesRequested: false,
    openPoints: ['Doppelbestellung?'],
    versions: [{ id: 'v1', versionNo: 1, status: 'DRAFT' }],
    requirements: [
      {
        id: 'r1',
        capability: 'payment',
        title: 'Retry',
        text: 'Das System SHALL wiederholen.',
        scenarios: [
          {
            id: 's1',
            title: 'Timeout',
            given: 'ein Timeout',
            when: 'Retry greift',
            then: 'neuer Versuch',
            origin: 'GENERATED',
            decisionTopics: [],
          },
        ],
      },
    ],
    tasks: [{ id: 't1', seq: 1, text: 'Layer bauen', done: false }],
  };
  quality = {
    overall: 'YELLOW',
    checks: [
      { code: 'TESTABILITY', label: 'Testbarkeit', level: 'GREEN', reason: 'ok' },
      { code: 'OPEN_POINTS', label: 'Offene Punkte', level: 'YELLOW', reason: '1 offene Punkte.' },
    ],
  };
});

const renderTab = () =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <SpecTab />
      </MemoryRouter>
    </QueryClientProvider>
  );

test('zeigt Szenarien mit Angenommen/Wenn/Dann und die Ampel mit Text', () => {
  renderTab();
  expect(screen.getByText('Angenommen')).toBeInTheDocument();
  expect(screen.getByText('neuer Versuch')).toBeInTheDocument();
  expect(screen.getByRole('region', { name: 'Qualitätsampel' })).toHaveTextContent('Gelb');
  expect(screen.getByRole('region', { name: 'Qualitätsampel' })).toHaveTextContent('1 offene Punkte.');
});

test('bei Hinweisen fragt Einreichen nach Bestätigung und Begründung', async () => {
  renderTab();
  await userEvent.click(screen.getByRole('button', { name: 'Zur Freigabe einreichen' }));
  expect(screen.getByRole('dialog')).toHaveTextContent('Doppelbestellung?');
  const confirm = screen.getByRole('button', { name: 'Trotzdem einreichen' });
  expect(confirm).toBeDisabled();
  await userEvent.type(screen.getByLabelText('Begründung für die Einreichung'), 'Owner hat die Lücke bewusst akzeptiert');
  await userEvent.click(confirm);
  expect(submit).toHaveBeenCalledWith({ confirmWarnings: true, overrideReason: 'Owner hat die Lücke bewusst akzeptiert' });
});

test('eine zu kurze Begründung blockiert die Einreichung trotz Hinweisen', async () => {
  renderTab();
  await userEvent.click(screen.getByRole('button', { name: 'Zur Freigabe einreichen' }));
  await userEvent.type(screen.getByLabelText('Begründung für die Einreichung'), 'zu kurz');
  expect(screen.getByRole('button', { name: 'Trotzdem einreichen' })).toBeDisabled();
});

test('eingereichte Version ist nur lesbar', () => {
  spec = { ...spec, status: 'IN_REVIEW' };
  renderTab();
  expect(screen.queryByRole('button', { name: 'Zur Freigabe einreichen' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Szenario hinzufügen/ })).not.toBeInTheDocument();
});

test('Repo-Ansicht zeigt die OpenSpec-Dateien', async () => {
  renderTab();
  await userEvent.click(screen.getByRole('button', { name: 'Exportdateien ansehen' }));
  expect(screen.getByText('openspec/changes/x/proposal.md')).toBeInTheDocument();
});
