import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TicketPlanPanel } from './TicketPlanPanel';

const create = vi.fn(async () => []);
let plan: unknown;

vi.mock('@/api/specPlanApi', () => ({
  useTicketPlan: () => ({ data: plan, isLoading: false, error: null }),
  useCreateTickets: () => ({ mutateAsync: create, isPending: false, error: null }),
}));

beforeEach(() => {
  create.mockClear();
  plan = {
    specVersionId: 'v2',
    items: [
      { requirementKey: 'k1', title: 'Login', scenarioTitles: ['Erfolg'], blockedBy: [], action: 'CREATE', ticketKey: null },
      { requirementKey: 'k2', title: 'Logout', scenarioTitles: [], blockedBy: ['Login'], action: 'UPDATE', ticketKey: 'PROJ-2' },
    ],
  };
});

describe('TicketPlanPanel', () => {
  it('zeigt Aktion und Blockierung je Anforderung', () => {
    render(<TicketPlanPanel specVersionId="v2" />);
    expect(screen.getByText('Anlegen')).toBeInTheDocument();
    expect(screen.getByText('Aktualisieren')).toBeInTheDocument();
    expect(screen.getByText('Blockiert durch: Login')).toBeInTheDocument();
  });

  it('confirmButtonDisabledUntilChecked', async () => {
    render(<TicketPlanPanel specVersionId="v2" />);
    const button = screen.getByRole('button', { name: 'Tickets anlegen' });
    expect(button).toBeDisabled();
    await userEvent.click(screen.getByRole('checkbox', { name: 'Ich habe die Vorschau geprüft' }));
    expect(button).toBeEnabled();
  });

  it('postsConfirmTrueAfterCheck', async () => {
    render(<TicketPlanPanel specVersionId="v2" />);
    await userEvent.click(screen.getByRole('checkbox', { name: 'Ich habe die Vorschau geprüft' }));
    await userEvent.click(screen.getByRole('button', { name: 'Tickets anlegen' }));
    expect(create).toHaveBeenCalledTimes(1);
  });
});
