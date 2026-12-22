import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import BoardPage from './BoardPage';

let role = 'RE';
let roles: string[] = [];
const board = vi.hoisted(() => ({ override: undefined as Record<string, unknown> | undefined }));
vi.mock('@/api/stageLabelApi', () => ({ useStageLabels: () => ({ data: undefined }), useRenameStageLabel: () => ({ mutateAsync: vi.fn(), isPending: false }) }));
vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ persona: { id: 'x', name: 'X', role, avatarColor: '#000' } }) }));
vi.mock('@/app/projectContext', () => ({ useActiveProjectId: () => 'p-1', useActiveProjectRoles: () => roles, useProjectOptional: () => undefined }));
vi.mock('@/api/hooks', () => ({
  useMoveCard: () => ({ mutateAsync: vi.fn() }),
  useBoard: () => board.override ?? ({
    data: {
      counts: { all: 22, features: 14, incidents: 8 },
      lastSync: new Date().toISOString(),
      columns: ['Entwurf', 'Freigabe', 'Umsetzung', 'Dev-Test', 'Dev-Staging', 'Production'].map((label, i) => ({
        stage: ['DRAFT', 'APPROVAL', 'IMPLEMENTATION', 'DEV_TEST', 'STAGING', 'PRODUCTION'][i],
        label,
        jiraStatus: ['To Do', 'To Do', 'In Progress', 'In Review', 'In Review', 'Done'][i],
        cards:
          i === 1
            ? [
                {
                  key: 'PROJ-365',
                  title: 'Benachrichtigung',
                  type: 'FEATURE',
                  category: 'FEATURE',
                  priority: 'MEDIUM',
                  stageHint: 'Wartet auf Freigabe',
                  responsible: [{ id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' }],
                },
              ]
            : [],
      })),
    },
  }),
}));

test('zeigt sechs Spalten mit JIRA-Status und Karten als Links', () => {
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.getAllByRole('region')).toHaveLength(6);
  expect(screen.getByRole('region', { name: /Freigabe/ })).toHaveTextContent('To Do');
  expect(screen.getByRole('link', { name: /PROJ-365/ })).toHaveAttribute('href', '/items/PROJ-365');
  expect(screen.getByText('Alle 22')).toBeInTheDocument();
});

test('PO sieht einen Hinweis, dass das Board nur lesbar ist', () => {
  role = 'PO';
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.getByText(/nur lesend/)).toBeInTheDocument();
  role = 'RE';
});

test('enthaelt keinen fabrizierten JIRA-Sync-Hinweis ("Mit JIRA abgeglichen vor 2 Min.")', () => {
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.queryByText(/Mit JIRA abgeglichen vor 2 Min\./i)).not.toBeInTheDocument();
});

test('zeigt bei einem Fehler eine Meldung mit Wiederholen statt einer leeren Seite', async () => {
  const refetch = vi.fn();
  board.override = { data: undefined, error: new Error('Board nicht erreichbar'), refetch };
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.getByRole('alert')).toHaveTextContent('Board nicht erreichbar');
  await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
  expect(refetch).toHaveBeenCalledTimes(1);
  board.override = undefined;
});

test('zeigt in einem leeren Projekt einen Einstieg statt nur leerer Spalten', () => {
  board.override = { data: { counts: { all: 0, features: 0, incidents: 0 }, lastSync: new Date().toISOString(), columns: [] } };
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.getByText(/Noch keine Tickets/)).toBeInTheDocument();
  expect(screen.getByText(/Neu anlegen/)).toBeInTheDocument();
  board.override = undefined;
});

test('filtert Karten per Suche und zeigt die Trefferzahl', async () => {
  board.override = undefined;
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  await userEvent.type(screen.getByTestId('board-search'), 'nichts-passt');
  expect(screen.queryByRole('link', { name: /PROJ-365/ })).not.toBeInTheDocument();
  expect(screen.getByText(/0 von 1 Tickets/)).toBeInTheDocument();
  await userEvent.clear(screen.getByTestId('board-search'));
  await userEvent.type(screen.getByTestId('board-search'), 'benach');
  expect(screen.getByRole('link', { name: /PROJ-365/ })).toBeInTheDocument();
});

test('Listenansicht zeigt Tickets als Liste mit Links', async () => {
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  await userEvent.click(screen.getByRole('button', { name: 'Liste' }));
  const list = screen.getByTestId('board-list');
  expect(list).toBeInTheDocument();
  expect(within(list).getByRole('link', { name: 'Benachrichtigung' })).toHaveAttribute('href', '/items/PROJ-365');
  expect(screen.queryByRole('region', { name: /Freigabe \(JIRA/ })).not.toBeInTheDocument();
});

test('sortiert die Liste nach Schlüssel und "/" springt ins Suchfeld', async () => {
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  await userEvent.click(screen.getByRole('button', { name: 'Liste' }));
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Sortierung' }), 'schluessel');
  expect(screen.getByRole('combobox', { name: 'Sortierung' })).toHaveValue('schluessel');
  await userEvent.click(document.body);
  fireEvent.keyDown(document.body, { key: '/' });
  expect(screen.getByTestId('board-search')).toHaveFocus();
});

test('PO darf Spalten benennen, der Schalter erscheint', async () => {
  board.override = undefined;
  roles = ['PO'];
  render(<MemoryRouter><BoardPage /></MemoryRouter>);
  expect(screen.getByRole('button', { name: 'Spalten benennen' })).toBeInTheDocument();
  roles = [];
});
