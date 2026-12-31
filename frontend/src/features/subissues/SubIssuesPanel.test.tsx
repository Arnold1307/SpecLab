import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { SubIssuesPanel } from './SubIssuesPanel';

const state = vi.hoisted(() => ({ data: undefined as unknown, create: vi.fn(), detach: vi.fn() }));

vi.mock('@/api/subIssueApi', () => ({
  useSubIssues: () => ({ data: state.data, error: null }),
  useSubIssueMutations: () => ({
    createChild: { mutateAsync: state.create, isPending: false },
    detach: { mutateAsync: state.detach, isPending: false },
  }),
}));

beforeEach(() => {
  state.data = {
    parent: null,
    children: [{ key: 'PROJ-11', title: 'Teil A', stage: 'PRODUCTION', stageHint: 'Live', }],
    total: 2,
    done: 1,
  };
  state.create.mockReset().mockResolvedValue({ key: 'PROJ-12' });
  state.detach.mockReset().mockResolvedValue(undefined);
});

test('zeigt Teilaufgaben und den Fortschritt', () => {
  render(<MemoryRouter><SubIssuesPanel itemKey="PROJ-10" /></MemoryRouter>);
  expect(screen.getByText('1 von 2 erledigt')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Teil A' })).toHaveAttribute('href', '/items/PROJ-11');
  expect(screen.getByRole('progressbar', { name: 'Teilaufgaben erledigt' })).toHaveAttribute('aria-valuenow', '50');
});

test('legt eine neue Teilaufgabe an', async () => {
  render(<MemoryRouter><SubIssuesPanel itemKey="PROJ-10" /></MemoryRouter>);
  await userEvent.type(screen.getByLabelText('Neue Teilaufgabe'), 'Neuer Schritt');
  await userEvent.click(screen.getByRole('button', { name: 'Anlegen' }));
  expect(state.create).toHaveBeenCalledWith({ title: 'Neuer Schritt', type: 'Task', priority: 'MEDIUM' });
});

test('zeigt das Elternteil und lässt sich lösen', async () => {
  state.data = { parent: { key: 'PROJ-5', title: 'Epic', stage: 'DRAFT', stageHint: null }, children: [], total: 0, done: 0 };
  render(<MemoryRouter><SubIssuesPanel itemKey="PROJ-10" /></MemoryRouter>);
  expect(screen.getByRole('link', { name: 'PROJ-5' })).toHaveAttribute('href', '/items/PROJ-5');
  await userEvent.click(screen.getByRole('button', { name: 'Lösen' }));
  expect(state.detach).toHaveBeenCalledWith('PROJ-10');
});
