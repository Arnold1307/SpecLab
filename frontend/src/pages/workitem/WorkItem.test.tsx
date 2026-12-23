import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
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

vi.mock('@/api/workflowHooks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/workflowHooks')>();
  return {
    ...actual,
    useWorkflowStatus: () => ({
      data: null,
      isLoading: false,
      error: null,
    }),
    useStartWorkflow: () => ({
      mutateAsync: vi.fn(),
      isPending: false,
    }),
    useWorkflowTemplates: () => ({
      data: [],
      isLoading: false,
      error: null,
    }),
    useCloneWorkflowTemplate: () => ({
      mutateAsync: vi.fn(),
      isPending: false,
    }),
    useRecordApproval: () => ({
      mutateAsync: vi.fn(),
      isPending: false,
    }),
  };
});

test('rendert WorkItemLayout mit Status-Pfad und Tabs und OverviewTab mit Verlauf', () => {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });

  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/items/PROJ-347']}>
        <Routes>
          <Route path="/items/:key" element={<WorkItemLayout />}>
            <Route index element={<OverviewTab />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );

  expect(screen.getByText('PROJ-347')).toBeInTheDocument();
  expect(screen.getByText('Jira: To Do')).toBeInTheDocument();
  expect(screen.getByText('Payment-Retry')).toBeInTheDocument();
  const actionBtn = screen.getByRole('button', { name: 'Werkstatt fortsetzen' });
  expect(actionBtn).toBeInTheDocument();
  expect(actionBtn).toHaveAttribute('href', '/items/PROJ-347/werkstatt');
  expect(screen.getByText(/Feature angelegt · Lena/)).toBeInTheDocument();
});
