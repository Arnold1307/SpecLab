import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { WorkflowStatus } from './WorkflowStatus';
import type { WorkflowStatusView } from '@/api/workflowTypes';
import { expectNoA11yViolations } from '@/__tests__/a11y';

const mockStatus: WorkflowStatusView = {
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
    { id: 'deploy', name: 'Deploy', approvers: [], requiredApprovals: 0 },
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
  createdAt: '2026-10-16T09:00:00Z',
};

function renderWithQuery(ui: React.ReactElement) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
}

describe('WorkflowStatus', () => {
  it('explains that the gate workflow is separate from the ticket phase', () => {
    renderWithQuery(<WorkflowStatus initialStatus={mockStatus} />);

    expect(screen.getByRole('heading', { name: 'Freigabe-Workflow' })).toBeInTheDocument();
    expect(screen.getByText(/läuft unabhängig von der Ticket-Phase/i)).toBeInTheDocument();
  });

  it('shows "Keine Freigabe nötig" instead of a 0/0 gate when the current phase needs no approval', () => {
    renderWithQuery(
      <WorkflowStatus
        initialStatus={{
          ...mockStatus,
          currentStage: 'draft',
          gateStatus: { stageId: 'draft', requiredApprovals: 0, approvalCount: 0, gateMet: true },
          currentGate: { stage: 'draft', requiredApprovals: 0, approvedCount: 0, met: true },
        }}
      />
    );

    expect(screen.getByRole('status', { name: 'Keine Freigabe nötig in dieser Phase' })).toBeInTheDocument();
    expect(screen.queryByText(/0\/0/)).not.toBeInTheDocument();
  });

  it('renders status header and embedded timeline', () => {
    renderWithQuery(<WorkflowStatus initialStatus={mockStatus} />);

    expect(screen.getByTestId('workflow-status')).toBeInTheDocument();
    expect(screen.getByText('standard-approval')).toBeInTheDocument();
    expect(screen.getByTestId('workflow-timeline')).toBeInTheDocument();
    expect(screen.getByText(/1 von 2 erforderlich/i)).toBeInTheDocument();
  });

  it('displays paused badge and re-submit action when paused', () => {
    const pausedStatus: WorkflowStatusView = {
      ...mockStatus,
      paused: true,
      gateStatus: {
        ...mockStatus.gateStatus!,
        paused: true,
      },
    };

    renderWithQuery(<WorkflowStatus initialStatus={pausedStatus} />);

    expect(screen.getByRole('status', { name: /pausiert/i })).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /nachbessern & re-submitten/i })
    ).toBeInTheDocument();
  });

  it('displays gate met badge and transition action when gate is met', () => {
    const gateMetStatus: WorkflowStatusView = {
      ...mockStatus,
      gateStatus: {
        ...mockStatus.gateStatus!,
        approvalCount: 2,
        gateMet: true,
      },
    };

    renderWithQuery(<WorkflowStatus initialStatus={gateMetStatus} />);

    expect(screen.getByRole('status', { name: /gate erfüllt/i })).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /in phase "approved" wechseln/i })
    ).toBeInTheDocument();
  });

  it('calls onOpenApprovalModal when decision button is clicked', () => {
    const onOpen = vi.fn();
    renderWithQuery(
      <WorkflowStatus initialStatus={mockStatus} onOpenApprovalModal={onOpen} />
    );

    const btn = screen.getByRole('button', { name: /freigabe entscheiden/i });
    fireEvent.click(btn);

    expect(onOpen).toHaveBeenCalledOnce();
  });

  it('toggles audit history panel', () => {
    renderWithQuery(<WorkflowStatus initialStatus={mockStatus} />);

    expect(screen.queryByTestId('workflow-history-section')).not.toBeInTheDocument();

    const toggleBtn = screen.getByRole('button', { name: /verlauf anzeigen/i });
    fireEvent.click(toggleBtn);

    expect(screen.getByTestId('workflow-history-section')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /verlauf ausblenden/i })).toBeInTheDocument();
  });

  it('passes accessibility assertions', async () => {
    const { container } = renderWithQuery(<WorkflowStatus initialStatus={mockStatus} />);
    await expectNoA11yViolations(container, 'WorkflowStatus');
  });
});
