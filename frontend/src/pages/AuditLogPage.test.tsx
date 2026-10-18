import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AuditLogPage from './AuditLogPage';
import * as auditApi from '@/api/auditApi';
import * as projectApi from '@/api/projectApi';
import { usePersona } from '@/app/PersonaProvider';

vi.mock('@/app/PersonaProvider', () => ({ usePersona: vi.fn() }));

function mount() {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><AuditLogPage /></QueryClientProvider>);
}

describe('AuditLogPage', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(usePersona).mockReturnValue({ admin: true } as ReturnType<typeof usePersona>);
    vi.spyOn(projectApi, 'listProjects').mockResolvedValue([]);
    vi.spyOn(auditApi, 'listAudit').mockResolvedValue({ content: [{ seq: 7, id: 'id', occurredAt: '2026-10-18T10:00:00Z', actorAccountId: 'account-id', actorKind: 'USER', projectId: null, action: 'GATE_APPROVED', targetType: 'WORK_ITEM', targetId: 'item-id', details: '{}', prevHash: '0'.repeat(64), hash: 'a'.repeat(64) }], totalPages: 2, totalElements: 26 });
  });

  it('shows entries, verifies the chain and exposes the exact corrupt sequence', async () => {
    vi.spyOn(auditApi, 'verifyAudit').mockResolvedValue({ valid: false, totalEntries: 26, firstCorruptedSeq: 7, headHash: null, message: 'Hash stimmt nicht überein.' });
    mount();
    expect(await screen.findByText('GATE_APPROVED')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Kette prüfen' }));
    expect(await screen.findByText('Manipulation bei Sequenz #7')).toBeInTheDocument();
    expect(screen.getByText('Hash stimmt nicht überein.')).toBeInTheDocument();
  });

  it('uses the same action filter for listing and export, and resets pagination', async () => {
    const download = vi.spyOn(auditApi, 'downloadAudit').mockResolvedValue();
    mount();
    await screen.findByText('GATE_APPROVED');
    fireEvent.click(screen.getByRole('button', { name: 'Weiter' }));
    await waitFor(() => expect(auditApi.listAudit).toHaveBeenCalledWith({}, 1));
    fireEvent.change(screen.getByLabelText('Aktion'), { target: { value: 'GATE_APPROVED' } });
    await waitFor(() => expect(auditApi.listAudit).toHaveBeenCalledWith({ action: 'GATE_APPROVED' }, 0));
    fireEvent.click(screen.getByRole('button', { name: 'CSV exportieren' }));
    expect(download).toHaveBeenCalledWith({ action: 'GATE_APPROVED' });
  });

  it('does not fetch audit data for ordinary users', () => {
    vi.mocked(usePersona).mockReturnValue({ admin: false, auditor: false } as ReturnType<typeof usePersona>);
    mount();
    expect(screen.getByRole('alert')).toHaveTextContent('Audit-Zugriff erfordert');
    expect(auditApi.listAudit).not.toHaveBeenCalled();
  });

  it('reports verification failures without claiming a valid chain', async () => {
    vi.spyOn(auditApi, 'verifyAudit').mockRejectedValue(new Error('Prüfung fehlgeschlagen'));
    mount();
    fireEvent.click(screen.getByRole('button', { name: 'Kette prüfen' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Prüfung fehlgeschlagen');
    expect(screen.queryByText(/Hash-Kette gültig/)).not.toBeInTheDocument();
  });
});
