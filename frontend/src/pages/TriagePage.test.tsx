import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import TriagePage from './TriagePage';

const state = vi.hoisted(() => ({
  data: undefined as unknown,
  error: null as unknown,
  decline: vi.fn(),
  accept: vi.fn(),
  duplicate: vi.fn(),
  intake: vi.fn(),
}));

vi.mock('@/app/projectContext', () => ({ useActiveProjectId: () => 'p-1' }));
vi.mock('@/api/triageApi', () => ({
  useTriage: () => ({ data: state.data, error: state.error, isLoading: false, refetch: vi.fn() }),
  useTriageMutations: () => ({
    accept: { mutateAsync: state.accept, isPending: false },
    decline: { mutateAsync: state.decline, isPending: false },
    duplicate: { mutateAsync: state.duplicate, isPending: false },
    intake: { mutateAsync: state.intake, isPending: false },
  }),
}));

const card = { key: 'PROJ-7', title: 'CSV-Export', description: 'Bitte', category: 'FEATURE', priority: 'MEDIUM', projectId: 'p-1', createdBy: 'lena', createdAt: new Date().toISOString() };

beforeEach(() => {
  state.data = [card];
  state.error = null;
  state.accept.mockReset().mockResolvedValue(undefined);
  state.decline.mockReset().mockResolvedValue(undefined);
  state.duplicate.mockReset().mockResolvedValue(undefined);
  state.intake.mockReset().mockResolvedValue({ key: 'PROJ-8' });
});

function renderPage() {
  return render(<MemoryRouter><TriagePage /></MemoryRouter>);
}

test('zeigt offene Tickets mit Aktionen', () => {
  renderPage();
  const row = screen.getByTestId('triage-card-PROJ-7');
  expect(within(row).getByRole('link', { name: 'CSV-Export' })).toHaveAttribute('href', '/items/PROJ-7');
  expect(within(row).getByRole('button', { name: 'Annehmen' })).toBeEnabled();
});

test('annehmen ruft die Aktion mit dem Schlüssel auf', async () => {
  renderPage();
  await userEvent.click(within(screen.getByTestId('triage-card-PROJ-7')).getByRole('button', { name: 'Annehmen' }));
  expect(state.accept).toHaveBeenCalledWith('PROJ-7');
});

test('ablehnen braucht einen Grund', async () => {
  renderPage();
  const row = screen.getByTestId('triage-card-PROJ-7');
  await userEvent.click(within(row).getByRole('button', { name: 'Ablehnen' }));
  const confirm = within(row).getByRole('button', { name: 'Ablehnen bestätigen' });
  expect(confirm).toBeDisabled();
  await userEvent.type(within(row).getByLabelText('Grund der Ablehnung'), 'Nicht im Scope');
  await userEvent.click(confirm);
  expect(state.decline).toHaveBeenCalledWith({ key: 'PROJ-7', reason: 'Nicht im Scope' });
});

test('Duplikat verlangt den Schlüssel des Originals', async () => {
  renderPage();
  const row = screen.getByTestId('triage-card-PROJ-7');
  await userEvent.click(within(row).getByRole('button', { name: 'Duplikat' }));
  await userEvent.type(within(row).getByLabelText(/Schlüssel des Originals/), 'PROJ-2');
  await userEvent.click(within(row).getByRole('button', { name: 'Duplikat bestätigen' }));
  expect(state.duplicate).toHaveBeenCalledWith({ key: 'PROJ-7', ofKey: 'PROJ-2' });
});

test('leerer Posteingang zeigt einen Einstieg', () => {
  state.data = [];
  renderPage();
  expect(screen.getByText('Der Posteingang ist leer')).toBeInTheDocument();
});

test('J wählt das nächste Ticket, 1 nimmt das gewählte an', async () => {
  state.data = [card, { ...card, key: 'PROJ-9', title: 'Zweites' }];
  renderPage();
  await userEvent.keyboard('j');
  expect(screen.getByTestId('triage-card-PROJ-9')).toHaveAttribute('data-selected', 'true');
  await userEvent.keyboard('1');
  expect(state.accept).toHaveBeenCalledWith('PROJ-9');
});

test('3 öffnet das Duplikat-Formular, Escape schließt es', async () => {
  renderPage();
  await userEvent.keyboard('3');
  expect(screen.getByLabelText(/Schlüssel des Originals/)).toBeInTheDocument();
  await userEvent.keyboard('{Escape}');
  expect(screen.queryByLabelText(/Schlüssel des Originals/)).not.toBeInTheDocument();
});
