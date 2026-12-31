import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import AcceptanceTab from './AcceptanceTab';

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({
    item: { id: 'item-1', key: 'PROJ-347', title: 'Payment-Retry', stage: 'STAGING' },
  }),
}));

const projectRoles = vi.hoisted(() => ({ roles: ['QA'] as string[] }));
vi.mock('@/app/projectContext', () => ({
  useActiveProjectRoles: () => projectRoles.roles,
}));

const mockSpec = {
  id: 'spec-1',
  workItemKey: 'PROJ-347',
  versionNo: 1,
  status: 'APPROVED',
};

let mockAcceptances: Array<{
  id: string;
  specVersionId: string;
  role: string;
  persona: { id: string; name: string; role: string; avatarColor: string };
  status: string;
  acceptedAt: string;
  retestReason: string | null;
  comment: string;
}> = [];

vi.mock('@/api/hooks', () => ({
  useSpec: () => ({ data: mockSpec, isLoading: false }),
  useAcceptances: () => ({ data: mockAcceptances }),
  useRecordAcceptance: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useRequestRetest: () => ({ mutateAsync: vi.fn(), isPending: false }),
}));

describe('AcceptanceTab', () => {
  it('enables the acceptance only for a QA or RE role in the active project', () => {
    projectRoles.roles = ['QA'];
    mockAcceptances = [];
    render(<AcceptanceTab />);
    expect(screen.getByRole('button', { name: /Abnehmen/i })).toBeEnabled();
  });

  it('disables acceptance with a hint when the project role is neither QA nor RE', () => {
    projectRoles.roles = ['DEV'];
    mockAcceptances = [];
    render(<AcceptanceTab />);
    expect(screen.getByRole('button', { name: /Abnehmen/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Abnehmen/i })).toHaveAttribute(
      'title',
      'Nur QA oder RE im Projekt darf abnehmen.'
    );
    projectRoles.roles = ['QA'];
  });

  it('renders honest EmptyState when no acceptances exist and keeps action buttons', () => {
    mockAcceptances = [];
    render(<AcceptanceTab />);

    expect(screen.getByRole('heading', { name: /Abnahme \(Gate 2\)/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Abnehmen/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Retest anfordern/i })).toBeInTheDocument();

    expect(
      screen.getByText('Noch keine Abnahme-Entscheidungen für diese Spec-Version protokolliert.')
    ).toBeInTheDocument();
    expect(screen.queryByText('Bereit zur Abnahme auf Staging.')).not.toBeInTheDocument();
  });

  it('renders real acceptance card when acceptances exist', () => {
    mockAcceptances = [
      {
        id: 'acc-1',
        specVersionId: 'spec-1',
        role: 'QA',
        persona: { id: 'sarah', name: 'Sarah', role: 'QA', avatarColor: '#10b981' },
        status: 'ACCEPTED',
        acceptedAt: '2026-09-25T10:00:00Z',
        retestReason: null,
        comment: 'QA-Prüfung erfolgreich',
      },
    ];
    render(<AcceptanceTab />);

    expect(screen.getByText('QA-Prüfung erfolgreich')).toBeInTheDocument();
    expect(
      screen.queryByText('Noch keine Abnahme-Entscheidungen für diese Spec-Version protokolliert.')
    ).not.toBeInTheDocument();
  });
});
