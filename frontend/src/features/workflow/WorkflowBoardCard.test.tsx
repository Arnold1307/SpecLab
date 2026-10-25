import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { WorkflowBoardCard } from './WorkflowBoardCard';
import { formatTimeInStage } from '@/features/workflow/formatTimeInStage';
import type { BoardCardView } from '@/api/workflowTypes';

const baseCard: BoardCardView = {
  instanceId: 'inst-1',
  workItemId: 'item-1',
  ticketKey: 'PROJ-200',
  title: 'Checkout Refactor',
  priority: 'HIGH',
  currentStage: 'proposal',
  stageEnteredAt: '2026-10-16T08:00:00Z',
  timeInStageSeconds: 3600,
  gateMet: false,
  paused: false,
  requiredApprovals: 2,
  currentApprovals: 1,
  approvers: ['role:lead-engineer', 'role:product-owner'],
  isOverdue: false,
};

function renderCard(card: BoardCardView, onOpenApproval?: (card: BoardCardView) => void) {
  return render(
    <MemoryRouter>
      <WorkflowBoardCard card={card} onOpenApproval={onOpenApproval} />
    </MemoryRouter>
  );
}

describe('formatTimeInStage', () => {
  it('formats durations under 1 minute', () => {
    expect(formatTimeInStage(0)).toBe('< 1 Min in Phase');
    expect(formatTimeInStage(59)).toBe('< 1 Min in Phase');
  });

  it('formats durations in minutes', () => {
    expect(formatTimeInStage(60)).toBe('1 Min in Phase');
    expect(formatTimeInStage(1800)).toBe('30 Min in Phase');
  });

  it('formats durations in hours', () => {
    expect(formatTimeInStage(3600)).toBe('1 Std in Phase');
    expect(formatTimeInStage(7200)).toBe('2 Std in Phase');
  });

  it('formats durations in days with singular and plural', () => {
    expect(formatTimeInStage(86400)).toBe('1 Tag in Phase');
    expect(formatTimeInStage(172800)).toBe('2 Tage in Phase');
  });
});

describe('WorkflowBoardCard', () => {
  it('renders ticket key, priority, title, approval count and time in stage', () => {
    renderCard(baseCard);

    expect(screen.getByTestId('board-card-PROJ-200')).toBeInTheDocument();
    expect(screen.getByText('PROJ-200')).toBeInTheDocument();
    expect(screen.getByText('HIGH')).toBeInTheDocument();
    expect(screen.getByText('Checkout Refactor')).toBeInTheDocument();
    expect(screen.getByText('1/2 Freigaben')).toBeInTheDocument();
    expect(screen.getByText('1 Std in Phase')).toBeInTheDocument();
  });

  it('renders Pausiert, Überfällig and Gate erfüllt badges appropriately', () => {
    renderCard({
      ...baseCard,
      paused: true,
      isOverdue: true,
      gateMet: true,
    });

    expect(screen.getByText('Pausiert')).toBeInTheDocument();
    expect(screen.getByText('Überfällig')).toBeInTheDocument();
    expect(screen.getByText('Gate erfüllt')).toBeInTheDocument();
    expect(screen.queryByText('1/2 Freigaben')).not.toBeInTheDocument();
  });

  it('calls onOpenApproval when clicking Entscheiden on a gated card', () => {
    const onOpenApproval = vi.fn();
    renderCard(baseCard, onOpenApproval);

    const btn = screen.getByRole('button', { name: /entscheiden/i });
    fireEvent.click(btn);

    expect(onOpenApproval).toHaveBeenCalledTimes(1);
    expect(onOpenApproval).toHaveBeenCalledWith(baseCard);
  });

  it('does not render Entscheiden button when requiredApprovals is 0', () => {
    const onOpenApproval = vi.fn();
    renderCard({ ...baseCard, requiredApprovals: 0 }, onOpenApproval);

    expect(screen.queryByRole('button', { name: /entscheiden/i })).not.toBeInTheDocument();
  });
});
