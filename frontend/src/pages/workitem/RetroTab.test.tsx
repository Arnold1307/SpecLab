import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import RetroTab from './RetroTab';

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({ item: { id: 'item-1', key: 'PROJ-347', title: 'Payment-Retry', stage: 'STAGING' } }),
}));

vi.mock('react-router', () => ({
  Link: ({ to, children, ...rest }: { to: string; children: React.ReactNode }) => (
    <a href={to} {...rest}>{children}</a>
  ),
}));

let mockSpec: { versions: Array<{ id: string; versionNo: number; status: string }> } | undefined;
vi.mock('@/api/hooks', () => ({
  useSpec: () => ({ data: mockSpec, isLoading: false }),
}));

let mockRetros: unknown[] = [];
const mutateAsync = vi.fn();
vi.mock('@/api/retroApi', () => ({
  useRetros: () => ({ data: mockRetros, isLoading: false }),
  useStartRetro: () => ({ mutateAsync, isPending: false }),
}));

vi.mock('@/features/ai/ModelSelector', () => ({
  ModelSelector: ({ purpose }: { purpose: string }) => <p>Modellwahl {purpose}</p>,
}));

let mockModelSaving = false;
vi.mock('@/api/aiModels', () => ({
  useModelSelectionPending: () => mockModelSaving,
}));

const approved = { versions: [{ id: 'v1', versionNo: 1, status: 'APPROVED' }] };

beforeEach(() => {
  mutateAsync.mockReset();
  mockRetros = [];
  mockSpec = approved;
  mockModelSaving = false;
});

describe('RetroTab', () => {
  it('disablesStartWithoutApprovedVersion', () => {
    mockSpec = { versions: [{ id: 'v1', versionNo: 1, status: 'DRAFT' }] };
    render(<RetroTab />);
    expect(screen.getByRole('button', { name: 'Retro starten' })).toBeDisabled();
    expect(screen.getByText('Eine Retro ist möglich, sobald eine Spec-Version freigegeben ist.')).toBeInTheDocument();
  });

  it('startsRetroWithNotes', async () => {
    mutateAsync.mockResolvedValue({});
    const user = userEvent.setup();
    render(<RetroTab />);
    await user.click(screen.getByRole('button', { name: 'Externe Rückmeldung hinzufügen' }));
    await user.type(screen.getByLabelText('Rückmeldung'), 'Kunde meldet doppelte Abbuchung');
    await user.type(screen.getByLabelText('Quelle (optional)'), 'Support 4711');
    await user.click(screen.getByRole('button', { name: 'Retro starten' }));
    expect(mutateAsync).toHaveBeenCalledWith({
      notes: [{ text: 'Kunde meldet doppelte Abbuchung', source: 'Support 4711' }],
    });
  });

  it('rendersRetroModelSelector', () => {
    render(<RetroTab />);
    expect(screen.getByText('Modellwahl RETRO')).toBeInTheDocument();
  });

  it('disablesStartWhileModelChoiceSaves', () => {
    mockModelSaving = true;
    render(<RetroTab />);
    expect(screen.getByRole('button', { name: 'Retro starten' })).toBeDisabled();
  });

  it('showsFindingsWithRefsAndState', () => {
    mockRetros = [
      {
        id: 'r1',
        createdAt: '2026-10-21T10:00:00Z',
        startedBy: 'p1',
        startedByName: 'Anna',
        model: 'claude',
        notes: [],
        findings: [
          {
            id: 'f1',
            text: 'Rundung war unklar',
            refs: [{ ref: 'q1', label: 'Rückfrage vom 20.10.2026 von Tom' }],
            proposal: { kind: 'DECISION', title: 'Rundung', knowledgeId: 'k1', state: 'ALREADY_PROPOSED' },
          },
        ],
      },
    ];
    render(<RetroTab />);
    expect(screen.getByText('Rundung war unklar')).toBeInTheDocument();
    expect(screen.getByText('Rückfrage vom 20.10.2026 von Tom')).toBeInTheDocument();
    expect(screen.getByText('bereits vorgeschlagen')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Zur Wissensbasis' })).toBeInTheDocument();
  });

  it('showsEmptyList', () => {
    render(<RetroTab />);
    expect(screen.getByText('Noch keine Retro.')).toBeInTheDocument();
  });

  it('limitsNotesToFive', async () => {
    const user = userEvent.setup();
    render(<RetroTab />);
    const add = screen.getByRole('button', { name: 'Externe Rückmeldung hinzufügen' });
    for (let i = 0; i < 5; i++) await user.click(add);
    expect(add).toBeDisabled();
    expect(screen.getAllByLabelText('Rückmeldung')).toHaveLength(5);
  });

  it('capsNoteInputsAtBackendLimits', async () => {
    const user = userEvent.setup();
    render(<RetroTab />);
    await user.click(screen.getByRole('button', { name: 'Externe Rückmeldung hinzufügen' }));
    expect(screen.getByLabelText('Rückmeldung')).toHaveAttribute('maxlength', '4000');
    expect(screen.getByLabelText('Quelle (optional)')).toHaveAttribute('maxlength', '500');
  });

  it('showsServerError', async () => {
    mutateAsync.mockRejectedValue(new Error('Es läuft bereits eine Retro.'));
    const user = userEvent.setup();
    render(<RetroTab />);
    await user.click(screen.getByRole('button', { name: 'Retro starten' }));
    expect(await screen.findByText('Es läuft bereits eine Retro.')).toBeInTheDocument();
  });
});
