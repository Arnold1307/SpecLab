import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import WorkflowBoardPage from './WorkflowBoardPage';
import { workflowApi } from '@/api/workflowApi';
import type { WorkflowBoardView } from '@/api/workflowTypes';

const mockBoardData: WorkflowBoardView = {
  columns: [
    {
      stageId: 'draft',
      stageName: 'Draft',
      cards: [
        {
          instanceId: 'inst-1',
          workItemId: 'item-1',
          ticketKey: 'PROJ-101',
          title: 'Payment Integration',
          priority: 'HIGH',
          currentStage: 'draft',
          stageEnteredAt: '2026-10-16T08:00:00Z',
          timeInStageSeconds: 7200,
          gateMet: false,
          paused: false,
          requiredApprovals: 0,
          currentApprovals: 0,
          approvers: [],
          isOverdue: false,
        },
      ],
    },
    {
      stageId: 'proposal',
      stageName: 'Proposal Review',
      cards: [
        {
          instanceId: 'inst-2',
          workItemId: 'item-2',
          ticketKey: 'PROJ-102',
          title: 'User Auth V2',
          priority: 'CRITICAL',
          currentStage: 'proposal',
          stageEnteredAt: '2026-10-15T08:00:00Z',
          timeInStageSeconds: 93600,
          gateMet: false,
          paused: false,
          requiredApprovals: 2,
          currentApprovals: 1,
          approvers: ['role:lead-engineer', 'role:product-owner'],
          isOverdue: true,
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
      expect(workflowApi.getWorkflowBoard).toHaveBeenCalledWith('AWAITING_ME');
    });

    const blockedBtn = screen.getByRole('button', { name: /blockiert/i });
    fireEvent.click(blockedBtn);

    await waitFor(() => {
      expect(workflowApi.getWorkflowBoard).toHaveBeenCalledWith('BLOCKED');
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
