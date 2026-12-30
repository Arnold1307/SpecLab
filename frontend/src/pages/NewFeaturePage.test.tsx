import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import NewFeaturePage from './NewFeaturePage';

const create = vi.fn(async () => ({ key: 'PROJ-347' }));
vi.mock('@/api/hooks', () => ({
  useOpenTickets: () => ({ isLoading: false, data: [
    { key: 'PROJ-347', title: 'Payment-Retry bei fehlgeschlagenen Transaktionen', type: 'Story', priority: 'HIGH', status: 'To Do', description: 'x', linked: false },
    { key: 'PROJ-371', title: 'Kundensuche nach Vertragsnummer', type: 'Story', priority: 'LOW', status: 'To Do', description: 'y', linked: false },
  ] }),
  useTicket: (key?: string) => ({ data: key ? { ticket: { key, title: 'Payment-Retry bei fehlgeschlagenen Transaktionen', description: 'Beschreibung', type: 'Story', priority: 'HIGH' },
    hint: { title: 'Zahlungsmodul (payment/)', ref: 'openwiki/payment.md@a3f9c2', excerpt: 'Circuit Breaker vorhanden' } } : undefined }),
  useCreateFromTicket: () => ({ mutateAsync: create, isPending: false, error: null }),
  useCreateTicket: () => ({ mutateAsync: vi.fn(), isPending: false, error: null }),
}));

test('Ticket wählen zeigt Code-Hinweis und legt Feature an', async () => {
  render(
    <MemoryRouter initialEntries={['/neu/feature']}>
      <Routes>
        <Route path="/neu/feature" element={<NewFeaturePage />} />
        <Route path="/items/:key/werkstatt" element={<p>Werkstatt offen</p>} />
      </Routes>
    </MemoryRouter>,
  );
  await userEvent.click(screen.getByRole('button', { name: /PROJ-347/ }));
  expect(screen.getByText(/Circuit Breaker vorhanden/)).toBeInTheDocument();
  expect(screen.getByText('openwiki/payment.md@a3f9c2')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Feature anlegen & Werkstatt starten' }));
  expect(create).toHaveBeenCalledWith('PROJ-347');
  expect(await screen.findByText('Werkstatt offen')).toBeInTheDocument();
});
