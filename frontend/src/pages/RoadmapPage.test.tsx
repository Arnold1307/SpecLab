import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import RoadmapPage from './RoadmapPage';

const state = vi.hoisted(() => ({ milestones: undefined as unknown, items: [] as unknown[], update: vi.fn(), assign: vi.fn(), create: vi.fn() }));

vi.mock('@/app/projectContext', () => ({ useActiveProjectId: () => 'p-1' }));
vi.mock('@/api/cycleApi', () => ({ useCycles: () => ({ data: { cycles: [], backlog: [] } }) }));
vi.mock('@/api/roadmapApi', () => ({
  useRoadmap: () => ({ data: state.milestones, error: null, isLoading: false, refetch: vi.fn() }),
  useRoadmapItems: () => ({ data: state.items }),
  useRoadmapMutations: () => ({
    create: { mutateAsync: state.create, isPending: false },
    update: { mutateAsync: state.update, isPending: false },
    assign: { mutateAsync: state.assign, isPending: false },
  }),
}));

const release = {
  id: 'm-1', name: 'Release 1', description: null, targetOn: '2099-09-30',
  progress: { total: 2, done: 1, percent: 50 },
  items: [{ key: 'PROJ-1', title: 'Export', stage: 'IMPLEMENTATION', stageHint: null }],
};

beforeEach(() => {
  state.milestones = [release];
  state.items = [
    { key: 'PROJ-1', title: 'Export', stage: 'IMPLEMENTATION' },
    { key: 'PROJ-2', title: 'Login', stage: 'DRAFT' },
    { key: 'PROJ-3', title: 'Altes', stage: 'ARCHIVED' },
  ];
  state.update.mockReset().mockResolvedValue(undefined);
  state.assign.mockReset().mockResolvedValue(undefined);
  state.create.mockReset().mockResolvedValue({ id: 'm-2' });
});

function renderPage() {
  return render(<MemoryRouter><RoadmapPage /></MemoryRouter>);
}

test('zeigt jeden Meilenstein als Marker auf der Zeitleiste mit Fortschritt', () => {
  renderPage();
  const row = screen.getByTestId('milestone-row-m-1');
  expect(within(row).getByRole('img', { name: /Release 1, Ziel 2099-09-30, 50 % erledigt/ })).toBeInTheDocument();
});

test('offene Tickets ohne Meilenstein lassen sich zuordnen; erledigte nicht', async () => {
  renderPage();
  expect(screen.getByText('PROJ-2')).toBeInTheDocument();
  expect(screen.queryByText('PROJ-3')).not.toBeInTheDocument();
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'PROJ-2 einem Meilenstein zuordnen' }), 'm-1');
  expect(state.assign).toHaveBeenCalledWith({ key: 'PROJ-2', milestoneId: 'm-1' });
});

test('Zieltermin ändern und speichern', async () => {
  renderPage();
  const card = screen.getByTestId('milestone-m-1');
  const date = within(card).getByLabelText('Zieltermin');
  await userEvent.clear(date);
  await userEvent.type(date, '2099-11-30');
  await userEvent.click(within(card).getByRole('button', { name: 'Speichern' }));
  expect(state.update).toHaveBeenCalledWith(expect.objectContaining({ id: 'm-1', targetOn: '2099-11-30' }));
});

test('ohne Meilensteine erscheint ein Einstieg', () => {
  state.milestones = [];
  renderPage();
  expect(screen.getByText('Noch kein Meilenstein')).toBeInTheDocument();
});
