import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import WorkItemLayout from './WorkItemLayout';
import OverviewTab from './OverviewTab';

vi.mock('@/api/hooks', () => ({
  useWorkItem: () => ({
    data: {
      key: 'PROJ-347',
      title: 'Payment-Retry',
      ticketStatus: 'To Do',
      stage: 'DRAFT',
      description: 'Zahlungsfehler sollen abgefangen werden.',
    },
    error: null,
  }),
  useTimeline: () => ({
    data: [
      { at: '2026-09-24T10:00:00Z', text: 'Feature angelegt', personaName: 'Lena' },
    ],
  }),
}));

test('rendert WorkItemLayout mit Status-Pfad und Tabs und OverviewTab mit Verlauf', () => {
  render(
    <MemoryRouter initialEntries={['/items/PROJ-347']}>
      <Routes>
        <Route path="/items/:key" element={<WorkItemLayout />}>
          <Route index element={<OverviewTab />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );

  expect(screen.getByText('PROJ-347 · JIRA: To Do')).toBeInTheDocument();
  expect(screen.getByText('Payment-Retry')).toBeInTheDocument();
  const actionBtn = screen.getByRole('button', { name: 'Werkstatt fortsetzen' });
  expect(actionBtn).toBeInTheDocument();
  expect(actionBtn).toHaveAttribute('href', '/items/PROJ-347/werkstatt');
  expect(screen.getByText(/Feature angelegt · Lena/)).toBeInTheDocument();
});
