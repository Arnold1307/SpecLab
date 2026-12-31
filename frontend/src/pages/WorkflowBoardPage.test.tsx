import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import WorkflowBoardPage from './WorkflowBoardPage';
import { workflowApi } from '@/api/workflowApi';
import type { WorkflowBoardView } from '@/api/workflowTypes';

vi.mock('@/app/projectContext', () => ({
  useActiveProjectId: () => 'proj-1',
}));

const mockBoardData: WorkflowBoardView = {
  columns: [
    {
      stage: 'draft',
      label: 'Draft',
      cards: [
        {
          workflowInstanceId: 'inst-1',
          workItemId: 'item-1',
          key: 'PROJ-101',
          title: 'Payment Integration',
          priority: 'HIGH',
          category: 'FEATURE',
          currentStage: 'draft',
          stageEnteredAt: '2026-10-16T08:00:00Z',
          paused: false,
          awaitingUser: false,
          approvedCount: 0,
          requiredApprovals: 0,
        },
      ],
    },
    {
      stage: 'proposal',
      label: 'Proposal Review',
      cards: [
        {
          workflowInstanceId: 'inst-2',
          workItemId: 'item-2',
          key: 'PROJ-102',
          title: 'User Auth V2',
          priority: 'CRITICAL',
          category: 'FEATURE',
          currentStage: 'proposal',
          stageEnteredAt: '2026-10-15T08:00:00Z',
          paused: false,
          awaitingUser: false,
          approvedCount: 1,
          requiredApprovals: 2,
        },
      ],
    },
  ],
  counts: {
    total: 2,
    awaitingMe: 1,
    blocked: 1,
  },
};

const mockTemplates = [
  {
    id: 't-1',
    templateKey: 'standard-approval',
    name: 'Standard Approval',
    version: '1.0',
    definition: JSON.stringify({ stages: [{ id: 's1' }] }),
    createdAt: '2026-10-16T10:00:00Z',
  },
];

vi.mock('@/api/workflowApi', () => ({
  workflowApi: {
    getWorkflowBoard: vi.fn(),
    getTemplates: vi.fn(),
    recordApproval: vi.fn(),
  },
}));

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <WorkflowBoardPage />
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('WorkflowBoardPage', () => {
  beforeEach(() => {
    (workflowApi.getWorkflowBoard as any).mockResolvedValue(mockBoardData);
    (workflowApi.getTemplates as any).mockResolvedValue(mockTemplates);
  });

  it('renders page header, counts and dynamic columns', async () => {
    renderPage();

    expect(await screen.findByText('Workflow Board')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /alle \(2\)/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /meine freigaben \(1\)/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /blockiert \(1\)/i })).toBeInTheDocument();

    expect(screen.getByTestId('column-draft')).toBeInTheDocument();
    expect(screen.getByTestId('column-proposal')).toBeInTheDocument();

    expect(screen.getByText('PROJ-101')).toBeInTheDocument();
    expect(screen.getByText('Payment Integration')).toBeInTheDocument();
    expect(screen.getByText('PROJ-102')).toBeInTheDocument();
    expect(screen.getByText('User Auth V2')).toBeInTheDocument();
  });

  it('filters board when clicking filter buttons', async () => {
    renderPage();

    await screen.findByText('Workflow Board');

    const awaitingBtn = screen.getByRole('button', { name: /meine freigaben/i });
    fireEvent.click(awaitingBtn);

    await waitFor(() => {
      expect(workflowApi.getWorkflowBoard).toHaveBeenCalledWith('AWAITING_ME', 'proj-1');
    });

    const blockedBtn = screen.getByRole('button', { name: /blockiert/i });
    fireEvent.click(blockedBtn);

    await waitFor(() => {
      expect(workflowApi.getWorkflowBoard).toHaveBeenCalledWith('BLOCKED', 'proj-1');
    });
  });

  it('opens approval modal when clicking Entscheiden on gated card', async () => {
    renderPage();

    const decideBtn = await screen.findByRole('button', { name: /entscheiden/i });
    fireEvent.click(decideBtn);

    expect(screen.getByTestId('approval-modal')).toBeInTheDocument();
    expect(screen.getByText(/freigabe entscheiden: User Auth V2/i)).toBeInTheDocument();
  });

  it('toggles Vorlagen verwalten section with TemplateSelector', async () => {
    renderPage();

    await screen.findByText('Workflow Board');
    const manageTemplatesBtn = screen.getByRole('button', { name: /vorlagen verwalten/i });
    fireEvent.click(manageTemplatesBtn);

    expect(screen.getByTestId('manage-templates-section')).toBeInTheDocument();
    expect(await screen.findByTestId('template-selector')).toBeInTheDocument();
    expect(screen.getByText('Standard Approval')).toBeInTheDocument();

    const closeBtn = screen.getByRole('button', { name: /^schließen$/i });
    fireEvent.click(closeBtn);

    expect(screen.queryByTestId('manage-templates-section')).not.toBeInTheDocument();
  });
});
