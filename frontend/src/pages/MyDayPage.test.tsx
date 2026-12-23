import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import MyDayPage from './MyDayPage';

const myDay = vi.hoisted(() => ({ state: {} as Record<string, unknown> }));

vi.mock('@/api/hooks', () => ({
  useMyDay: () => myDay.state,
}));

const loaded = {
  isLoading: false,
  data: {
    persona: { id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' },
    tasks: [
      { kind: 'APPROVE', key: 'PROJ-365', title: 'Benachrichtigung bei Vertragsablauf', text: 'Wartet auf deine Freigabe', link: '/items/PROJ-365/freigabe' },
      { kind: 'CONTINUE_WORKSHOP', key: 'PROJ-362', title: 'PDF-Export', text: 'Werkstatt fortsetzen · Prüfen 2/6', link: '/items/PROJ-362/werkstatt' },
    ],
    stats: { inWork: 7, awaitingApproval: 2, inAcceptance: 6, liveThisWeek: 1 },
    recent: [],
  },
};

beforeEach(() => {
  myDay.state = loaded;
});

test('zeigt Begrüßung, Aufgaben als Links und Kennzahlen', () => {
  render(<MemoryRouter><MyDayPage /></MemoryRouter>);
  expect(screen.getByRole('heading', { level: 1, name: /Lena/ })).toBeInTheDocument();
  expect(screen.getByText('2 Dinge warten auf dich')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /PROJ-365/ })).toHaveAttribute('href', '/items/PROJ-365/freigabe');
  expect(screen.getByText('Warten auf Freigabe').closest('div')).toHaveTextContent('2');
});

test('zeigt bei einem Fehler eine Meldung mit Wiederholen statt des Skeletons', async () => {
  const refetch = vi.fn();
  myDay.state = { isLoading: false, data: undefined, error: new Error('Serverfehler'), refetch };
  render(<MemoryRouter><MyDayPage /></MemoryRouter>);
  expect(screen.getByRole('alert')).toHaveTextContent('Serverfehler');
  await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
  expect(refetch).toHaveBeenCalledTimes(1);
});

test('bietet bei leerer Aufgabenliste direkte nächste Schritte', () => {
  myDay.state = { ...loaded, data: { ...loaded.data, tasks: [] } };
  render(<MemoryRouter><MyDayPage /></MemoryRouter>);
  expect(screen.getByRole('link', { name: 'Feature anlegen' })).toHaveAttribute('href', '/neu/feature');
  expect(screen.getByRole('link', { name: 'Board öffnen' })).toHaveAttribute('href', '/board');
});
