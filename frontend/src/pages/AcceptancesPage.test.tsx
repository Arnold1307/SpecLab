import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import AcceptancesPage from './AcceptancesPage';

vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({
    persona: { id: 'sarah', name: 'Sarah', role: 'QA', avatarColor: '#10b981' },
  }),
}));

const mockUseSpec = vi.fn();
const mockUseAcceptances = vi.fn();

vi.mock('@/api/hooks', () => ({
  useBoard: () => ({
    data: {
      columns: [
        {
          stage: 'STAGING',
          label: 'Dev-Staging',
          jiraStatus: 'In Review',
          cards: [
            { key: 'PROJ-101', title: 'Payment Service', priority: 'HIGH', type: 'FEATURE' },
            { key: 'PROJ-102', title: 'Invoice Export', priority: 'MEDIUM', type: 'FEATURE' },
            { key: 'PROJ-103', title: 'User Profile', priority: 'LOW', type: 'FEATURE' },
          ],
        },
      ],
      counts: { all: 3, features: 3, incidents: 0 },
    },
    isLoading: false,
    isError: false,
  }),
  useInbox: () => ({ data: [] }),
  useSpec: (key: string) => {
    mockUseSpec(key);
    return {
      data: {
        id: `spec-${key}`,
        workItemKey: key,
        versionNo: 1,
        status: 'APPROVED',
      },
      isLoading: false,
      isError: false,
    };
  },
  useAcceptances: (specId: string) => {
    mockUseAcceptances(specId);
    return {
      data: [
        {
          id: `acc-${specId}`,
          specVersionId: specId,
          role: 'QA',
          persona: { id: 'sarah', name: 'Sarah', role: 'QA', avatarColor: '#10b981' },
          status: 'ACCEPTED',
          acceptedAt: '2026-09-25T10:00:00Z',
          retestReason: null,
          comment: `Abnahme für ${specId}`,
        },
      ],
      isLoading: false,
    };
  },
  useRecordAcceptance: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useRequestRetest: () => ({ mutateAsync: vi.fn(), isPending: false }),
}));

describe('AcceptancesPage N+1 Query Prevention', () => {
  it('only queries useSpec and useAcceptances for the active card, not all 3 candidates', () => {
    mockUseSpec.mockClear();
    mockUseAcceptances.mockClear();

    render(
      <MemoryRouter>
        <AcceptancesPage />
      </MemoryRouter>
    );

    // Left pane has all 3 candidate buttons
    expect(screen.getByText('PROJ-101')).toBeInTheDocument();
    expect(screen.getByText('PROJ-102')).toBeInTheDocument();
    expect(screen.getByText('PROJ-103')).toBeInTheDocument();

    // But useSpec was ONLY called for the active key (PROJ-101), NOT for PROJ-102 or PROJ-103!
    expect(mockUseSpec).toHaveBeenCalledWith('PROJ-101');
    expect(mockUseSpec).not.toHaveBeenCalledWith('PROJ-102');
    expect(mockUseSpec).not.toHaveBeenCalledWith('PROJ-103');

    // And useAcceptances was ONLY called for spec-PROJ-101
    expect(mockUseAcceptances).toHaveBeenCalledWith('spec-PROJ-101');
    expect(mockUseAcceptances).not.toHaveBeenCalledWith('spec-PROJ-102');

    // Selecting PROJ-102 switches the active feature
    const card2Btn = screen.getByRole('button', { name: /PROJ-102/i });
    fireEvent.click(card2Btn);

    expect(mockUseSpec).toHaveBeenCalledWith('PROJ-102');
  });
});
