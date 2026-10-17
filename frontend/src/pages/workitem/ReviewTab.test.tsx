import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import ReviewTab from './ReviewTab';
import { workflowApi } from '@/api/workflowApi';

let specStatus = 'IN_REVIEW';
let reviewData: any = {};

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({
    item: {
      key: 'PROJ-347',
      title: 'Payment Retry',
      stage: 'APPROVAL',
      description: 'Payment retry handling',
    },
  }),
}));

vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({
    persona: {
      id: 'tom',
      name: 'Tom',
      role: 'DEV',
      avatarColor: '#000',
    },
  }),
}));

vi.mock('@/api/hooks', () => ({
  useSpec: () => ({
    data: {
      id: 'v1',
      status: specStatus,
      versionNo: 1,
      why: 'w',
      what: 'w',
      designMd: '',
      openPoints: [],
      versions: [],
      tasks: [],
      requirements: [{ id: 'r1', capability: 'p', title: 'Retry', text: 'SHALL', scenarios: [] }],
    },
  }),
  useReview: () => ({ data: reviewData }),
  useQuality: () => ({ data: { overall: 'GREEN', checks: [] } }),
  useComment: () => ({ mutateAsync: vi.fn() }),
  useResolveComment: () => ({ mutateAsync: vi.fn() }),
}));

vi.mock('@/api/workflowApi', () => ({
  workflowApi: {
    getWorkflowStatus: vi.fn(),
    getWorkflowHistory: vi.fn(),
    recordApproval: vi.fn(),
    resubmitWorkflow: vi.fn(),
    transitionWorkflow: vi.fn(),
  },
}));

const mockStatus = {
  instanceId: 'inst-123',
  workItemId: 'item-123',
  ticketKey: 'PROJ-347',
  title: 'Payment Retry',
  templateKey: 'standard-approval',
  currentStage: 'proposal',
  stageEnteredAt: '2026-10-16T09:00:00Z',
  stages: [
    { id: 'draft', name: 'Draft', approvers: [], requiredApprovals: 0 },
    {
      id: 'proposal',
      name: 'Proposal Review',
      approvers: ['role:lead-engineer', 'role:product-owner'],
      requiredApprovals: 2,
    },
    { id: 'approved', name: 'Approved', approvers: [], requiredApprovals: 0 },
  ],
  gateStatus: {
    stageId: 'proposal',
    requiredApprovals: 2,
    approvalCount: 1,
    rejectionCount: 0,
    gateMet: false,
    paused: false,
    decisions: [
      {
        id: 'd-1',
        workflowInstanceId: 'inst-123',
        personaId: 'alex',
        decision: 'APPROVED',
        comment: 'LGTM',
        decidedAt: '2026-10-16T09:30:00Z',
      },
    ],
  },
  latestDecisions: [
    {
      id: 'd-1',
      workflowInstanceId: 'inst-123',
      personaId: 'alex',
      decision: 'APPROVED',
      comment: 'LGTM',
      decidedAt: '2026-10-16T09:30:00Z',
    },
  ],
  paused: false,
  blocked: false,
};

function renderComponent() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <ReviewTab />
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('ReviewTab', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    specStatus = 'IN_REVIEW';
    reviewData = {
      specVersionId: 'v1',
      specStatus: 'IN_REVIEW',
      comments: [],
    };
    (workflowApi.getWorkflowStatus as any).mockResolvedValue(mockStatus);
    (workflowApi.getWorkflowHistory as any).mockResolvedValue([]);
  });

  it('rendert Hinweis wenn noch nicht eingereicht', () => {
    specStatus = 'DRAFT';
    renderComponent();

    expect(screen.getByText('Noch nicht eingereicht')).toBeInTheDocument();
  });

  it('rendert Workflow-Status und Spec-Dokument', async () => {
    renderComponent();

    expect(await screen.findByTestId('workflow-status')).toBeInTheDocument();
    expect(screen.getByText('standard-approval')).toBeInTheDocument();
    expect(screen.getByText('Retry')).toBeInTheDocument();
  });

  it('öffnet ApprovalModal beim Klick auf Freigabe entscheiden und übermittelt Entscheidung', async () => {
    (workflowApi.recordApproval as any).mockResolvedValueOnce({
      instanceId: 'inst-123',
      currentStage: 'proposal',
    });

    renderComponent();

    const openBtn = await screen.findByRole('button', { name: /freigabe entscheiden/i });
    fireEvent.click(openBtn);

    expect(screen.getByTestId('approval-modal')).toBeInTheDocument();

    const submitBtn = screen.getByRole('button', { name: /entscheidung übermitteln/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(workflowApi.recordApproval).toHaveBeenCalledWith('PROJ-347', {
        decision: 'APPROVED',
        comment: undefined,
      });
    });
  });

  it('zeigt vorherigen Änderungswunsch als Alert', async () => {
    reviewData = {
      specVersionId: 'v1',
      specStatus: 'IN_REVIEW',
      comments: [],
      previousChangeRequest: {
        personaName: 'Paul',
        comment: 'Retry-Grenze fehlt',
      },
    };

    renderComponent();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Paul hat Änderungen angefordert: „Retry-Grenze fehlt“');
  });
});
