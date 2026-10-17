import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import ReleaseTab from './ReleaseTab';

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({
    item: { id: 'item-1', key: 'PROJ-347', title: 'Payment-Retry', stage: 'STAGING' },
  }),
}));

const mockSpec = {
  id: 'spec-12345678',
  workItemKey: 'PROJ-347',
  versionNo: 1,
  status: 'APPROVED',
};

let mockDemoPhases: Array<{
  id: string;
  phase: string;
  phaseLabel: string;
  startedAt: string;
  completedAt: string | null;
  simulatorNotes: string | null;
  completed: boolean;
}> = [];

vi.mock('@/api/hooks', () => ({
  useSpec: () => ({ data: mockSpec, isLoading: false }),
  useReleaseDemoStatus: () => ({ data: mockDemoPhases }),
  useStartDemoSimulation: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useReleaseToProd: () => ({ mutateAsync: vi.fn(), isPending: false }),
}));

describe('ReleaseTab', () => {
  it('renders honest EmptyState and labeled trigger when no demo phases exist', () => {
    mockDemoPhases = [];
    render(<ReleaseTab />);

    expect(screen.getByRole('button', { name: /Demo-Simulation starten/i })).toBeInTheDocument();
    expect(
      screen.getByText(/Noch keine Demo-Simulation gestartet/i)
    ).toBeInTheDocument();
    expect(screen.queryByText('Release spec-123')).not.toBeInTheDocument();
  });

  it('renders demo phases and release card when phases exist', () => {
    mockDemoPhases = [
      {
        id: 'phase-1',
        phase: 'STAGING_DEPLOY',
        phaseLabel: 'Staging Deployment',
        startedAt: '2026-09-25T10:00:00Z',
        completedAt: '2026-09-25T10:05:00Z',
        simulatorNotes: 'Deployment erfolgreich',
        completed: true,
      },
    ];
    render(<ReleaseTab />);

    expect(screen.getByText('Staging Deployment')).toBeInTheDocument();
    expect(screen.getByText('Deployment erfolgreich')).toBeInTheDocument();
  });
});
