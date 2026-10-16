import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { WorkflowTimeline } from './WorkflowTimeline';
import type { StageInfoView, ApprovalGateStatus } from '@/api/workflowTypes';

const mockStages: StageInfoView[] = [
  {
    id: 'draft',
    name: 'Draft',
    description: 'Initial drafting',
    approvers: [],
    requiredApprovals: 0,
  },
  {
    id: 'proposal',
    name: 'Proposal Review',
    description: 'Lead & PO approval',
    approvers: ['role:lead-engineer', 'role:product-owner'],
    requiredApprovals: 2,
    timeout: 172800,
    timeoutUnit: 'seconds',
  },
  {
    id: 'approved',
    name: 'Approved',
    description: 'Ready for deploy',
    approvers: [],
    requiredApprovals: 0,
  },
  {
    id: 'deploy',
    name: 'Deployment',
    description: 'Released to production',
    approvers: [],
    requiredApprovals: 0,
  },
];

describe('WorkflowTimeline', () => {
  it('renders all stages in semantic list with accessible labels', () => {
    render(<WorkflowTimeline stages={mockStages} currentStageId="proposal" />);

    const list = screen.getByRole('list', { name: /workflow-phasen/i });
    expect(list).toBeInTheDocument();

    expect(screen.getByText('Draft')).toBeInTheDocument();
    expect(screen.getByText('Proposal Review')).toBeInTheDocument();
    expect(screen.getByText('Approved')).toBeInTheDocument();
    expect(screen.getByText('Deployment')).toBeInTheDocument();
  });

  it('marks current stage with aria-current="step"', () => {
    render(<WorkflowTimeline stages={mockStages} currentStageId="proposal" />);

    const currentStep = screen.getByRole('listitem', { current: 'step' });
    expect(currentStep).toBeInTheDocument();
    expect(currentStep).toHaveTextContent('Proposal Review');
  });

  it('indicates completed stages with checkmark', () => {
    render(<WorkflowTimeline stages={mockStages} currentStageId="approved" />);

    expect(screen.getAllByLabelText('Abgeschlossen')).toHaveLength(2); // draft and proposal
  });

  it('displays paused state when rejection pause is active', () => {
    const gateStatus: ApprovalGateStatus = {
      stageId: 'proposal',
      requiredApprovals: 2,
      approvalCount: 1,
      rejectionCount: 1,
      gateMet: false,
      paused: true,
      decisions: [],
    };

    render(
      <WorkflowTimeline
        stages={mockStages}
        currentStageId="proposal"
        gateStatus={gateStatus}
      />
    );

    expect(screen.getByLabelText('Pausiert / Nachbesserung')).toBeInTheDocument();
  });

  it('expands details panel on clicking a stage', () => {
    render(<WorkflowTimeline stages={mockStages} currentStageId="proposal" />);

    expect(screen.queryByTestId('stage-details-panel')).not.toBeInTheDocument();

    const proposalBtn = screen.getByRole('button', { name: /proposal review/i });
    fireEvent.click(proposalBtn);

    const panel = screen.getByTestId('stage-details-panel');
    expect(panel).toBeInTheDocument();
    expect(panel).toHaveTextContent('Lead & PO approval');
    expect(panel).toHaveTextContent('role:lead-engineer');
    expect(panel).toHaveTextContent('role:product-owner');
  });

  it('triggers onSelectStage callback if provided', () => {
    const onSelect = vi.fn();
    render(
      <WorkflowTimeline
        stages={mockStages}
        currentStageId="proposal"
        onSelectStage={onSelect}
      />
    );

    const draftBtn = screen.getByRole('button', { name: /draft/i });
    fireEvent.click(draftBtn);

    expect(onSelect).toHaveBeenCalledWith('draft');
  });
});
