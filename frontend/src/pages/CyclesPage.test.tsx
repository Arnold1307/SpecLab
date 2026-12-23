import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import CyclesPage from './CyclesPage';

const state = vi.hoisted(() => ({ data: undefined as unknown, close: vi.fn(), start: vi.fn(), assign: vi.fn() }));

vi.mock('@/app/projectContext', () => ({ useActiveProjectId: () => 'p-1' }));
vi.mock('@/api/cycleApi', () => ({
  useCycles: () => ({ data: state.data, error: null, isLoading: false, refetch: vi.fn() }),
  useCycleMutations: () => ({
    create: { mutateAsync: vi.fn(), isPending: false },
    start: { mutateAsync: state.start, isPending: false },
    close: { mutateAsync: state.close, isPending: false },
    assign: { mutateAsync: state.assign, isPending: false },
  }),
}));

const item = { key: 'PROJ-1', title: 'Export', stage: 'IMPLEMENTATION', stageHint: 'Coding', cycleId: 'c-1' };
const active = {
  id: 'c-1', name: 'Sprint 1', startsOn: '2099-01-05', endsOn: '2099-01-19', state: 'ACTIVE',
  stats: { total: 4, done: 2, inProgress: 1, progress: 56 }, items: [item],
};
const planned = { id: 'c-2', name: 'Sprint 2', startsOn: '2099-01-20', endsOn: '2099-02-02', state: 'PLANNED', stats: { total: 0, done: 0, inProgress: 0, progress: 0 }, items: [] };

beforeEach(() => {
  state.data = { cycles: [active, planned], backlog: [{ key: 'PROJ-9', title: 'Später', stage: 'DRAFT', stageHint: null, cycleId: null }] };
  state.close.mockReset().mockResolvedValue({ moved: 1, released: 0, nextCycle: 'Sprint 2' });
  state.start.mockReset().mockResolvedValue(undefined);
  state.assign.mockReset().mockResolvedValue(undefined);
});

function renderPage() {
  return render(<MemoryRouter><CyclesPage /></MemoryRouter>);
}

test('zeigt den laufenden Zyklus mit Fortschritt', () => {
  renderPage();
  const card = screen.getByTestId('cycle-c-1');
  expect(within(card).getByRole('progressbar', { name: 'Fortschritt' })).toHaveAttribute('aria-valuenow', '56');
  expect(within(card).getByText(/2 von 4 erledigt/)).toBeInTheDocument();
});

test('Abschließen verlangt eine Bestätigung und zeigt den Übertrag', async () => {
  renderPage();
  const card = screen.getByTestId('cycle-c-1');
  await userEvent.click(within(card).getByRole('button', { name: 'Abschließen' }));
  expect(within(card).getByText(/wandern in den nächsten geplanten Zyklus/)).toBeInTheDocument();
  await userEvent.click(within(card).getByRole('button', { name: 'Ja, abschließen' }));
  expect(state.close).toHaveBeenCalledWith('c-1');
});

test('Ticket aus dem Backlog wird in einen Zyklus eingeplant', async () => {
  renderPage();
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'PROJ-9 in Zyklus einplanen' }), 'c-2');
  expect(state.assign).toHaveBeenCalledWith({ key: 'PROJ-9', cycleId: 'c-2' });
});

test('geplanten Zyklus starten', async () => {
  renderPage();
  await userEvent.click(within(screen.getByTestId('cycle-c-2')).getByRole('button', { name: 'Starten' }));
  expect(state.start).toHaveBeenCalledWith('c-2');
});
