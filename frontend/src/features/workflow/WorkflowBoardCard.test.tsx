import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { WorkflowBoardCard } from './WorkflowBoardCard';
import { formatTimeInStage, secondsSince } from '@/features/workflow/formatTimeInStage';
import type { BoardCardView } from '@/api/workflowTypes';

// Zeitstempel relativ zu „jetzt“, damit die Dauer in der Phase stabil bleibt.
const oneHourAgo = () => new Date(Date.now() - 3600 * 1000).toISOString();

const baseCard: BoardCardView = {
  workflowInstanceId: 'inst-1',
  workItemId: 'item-1',
  key: 'PROJ-200',
  title: 'Checkout Refactor',
  priority: 'HIGH',
  category: 'FEATURE',
  currentStage: 'proposal',
  stageEnteredAt: oneHourAgo(),
  paused: false,
  awaitingUser: false,
  approvedCount: 1,
  requiredApprovals: 2,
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

describe('secondsSince', () => {
  const now = Date.parse('2026-12-21T12:00:00Z');

  it('counts seconds since the stage was entered', () => {
    expect(secondsSince('2026-12-21T11:00:00Z', now)).toBe(3600);
  });

  it('returns 0 for missing or invalid timestamps instead of NaN', () => {
    expect(secondsSince(undefined, now)).toBe(0);
    expect(secondsSince('kein-datum', now)).toBe(0);
  });

  it('never returns negative durations for timestamps in the future', () => {
    expect(secondsSince('2026-12-21T13:00:00Z', now)).toBe(0);
  });
});

describe('WorkflowBoardCard', () => {
  it('links to the work item by its key and shows key, priority, title, approvals and time in stage', () => {
    renderCard(baseCard);

    expect(screen.getByTestId('board-card-PROJ-200')).toBeInTheDocument();
    expect(screen.getByText('PROJ-200')).toBeInTheDocument();
    expect(screen.getByText('HIGH')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Checkout Refactor' })).toHaveAttribute('href', '/items/PROJ-200');
    expect(screen.getByText('1/2 Freigaben')).toBeInTheDocument();
    expect(screen.getByText('1 Std in Phase')).toBeInTheDocument();
  });

  it('never shows NaN or undefined in the card', () => {
    const { container } = renderCard({ ...baseCard, stageEnteredAt: '' });

    expect(container.textContent).not.toMatch(/NaN|undefined/);
    expect(screen.getByText('< 1 Min in Phase')).toBeInTheDocument();
  });

  it('renders Pausiert and Gate erfüllt badges when the approvals are reached', () => {
    renderCard({
      ...baseCard,
      paused: true,
      approvedCount: 2,
    });

    expect(screen.getByText('Pausiert')).toBeInTheDocument();
    expect(screen.getByText('Gate erfüllt')).toBeInTheDocument();
    expect(screen.queryByText('2/2 Freigaben')).not.toBeInTheDocument();
  });

  it('calls onOpenApproval when clicking Entscheiden on a gated card', () => {
    const onOpenApproval = vi.fn();
    renderCard(baseCard, onOpenApproval);

    const btn = screen.getByRole('button', { name: /entscheiden/i });
    fireEvent.click(btn);

    expect(onOpenApproval).toHaveBeenCalledTimes(1);
    expect(onOpenApproval).toHaveBeenCalledWith(baseCard);
  });

  it('marks the card when it is waiting for the current user', () => {
    renderCard({ ...baseCard, awaitingUser: true }, vi.fn());

    expect(screen.getByRole('button', { name: /du bist dran/i })).toBeInTheDocument();
  });

  it('does not render Entscheiden button when requiredApprovals is 0', () => {
    const onOpenApproval = vi.fn();
    renderCard({ ...baseCard, requiredApprovals: 0 }, onOpenApproval);

    expect(screen.queryByRole('button', { name: /entscheiden/i })).not.toBeInTheDocument();
  });
});
