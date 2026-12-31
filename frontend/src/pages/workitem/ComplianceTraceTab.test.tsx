import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import ComplianceTraceTab from './ComplianceTraceTab';
import * as auditApi from '@/api/auditApi';
import type { ComplianceTrace } from '@/api/types';

vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: false, auditor: true }) }));

function mount() {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={['/items/SPEC-1/compliance']}><Routes><Route path="/items/:key/compliance" element={<ComplianceTraceTab />} /></Routes></MemoryRouter>
  </QueryClientProvider>);
}

describe('ComplianceTraceTab', () => {
  beforeEach(() => vi.restoreAllMocks());

  it('shows lifecycle evidence, explicit gaps and the report watermark, then downloads', async () => {
    vi.spyOn(auditApi, 'getTrace').mockResolvedValue({
      workItem: { key: 'SPEC-1', title: 'SSO', ticketStatus: 'OPEN' },
      specVersions: [{ id: 'spec', versionNo: 2, status: 'APPROVED', createdAt: '2026-10-18T10:00:00Z', mergeRequestRef: '!42' }],
      specProvenance: [{ specVersionId: 'spec', versionNo: 2, authorPersonaId: 'author', authorName: 'Autorin', contentHash: 'b'.repeat(64), diff: '--- v1\n+++ v2\n-old\n+new\n' }],
      workshopDecisions: [{ id: 'd1', topic: 'Login', text: 'SSO verwenden', status: 'CONFIRMED' }],
      workshopTranscript: [{ seq: 1, sender: 'AI', content: 'Was ist das Ziel?', personaId: null, personaName: null, createdAt: '2026-10-18T10:00:00Z' }],
      approvals: [{ specVersionId: 'spec', versionNo: 2, approval: { personaId: 'former', personaName: 'Ehemalige Person #1234', role: 'QA', verdict: 'APPROVED', at: '2026-10-18T10:00:00Z' } }],
      release: null, auditEvents: [], transitions: [],
      gaps: [{ code: 'GAP_NO_RELEASE', severity: 'CRITICAL', message: 'Release-Nachweis fehlt.' }],
      auditHeadHash: 'a'.repeat(64), generatedAt: '2026-10-18T11:00:00Z',
    } as ComplianceTrace);
    const download = vi.spyOn(auditApi, 'downloadTrace').mockResolvedValue();
    mount();
    expect(await screen.findByText('Compliance & Trace')).toBeInTheDocument();
    expect(screen.getByText(/SSO verwenden/)).toBeInTheDocument();
    expect(screen.getByText(/Ehemalige Person #1234/)).toBeInTheDocument();
    expect(screen.getByText(/Release-Nachweis fehlt/)).toBeInTheDocument();
    expect(screen.getByText('a'.repeat(64))).toBeInTheDocument();
    expect(screen.getByText('Inhaltsdiff v2 · Autor: Autorin')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Trace herunterladen' }));
    expect(download).toHaveBeenCalledWith('SPEC-1');
  });

  it('offers a retry after a failed trace load', async () => {
    const trace = {
      workItem: { key: 'SPEC-1', title: 'SSO', ticketStatus: 'OPEN' },
      specVersions: [], specProvenance: [], workshopDecisions: [], workshopTranscript: [], approvals: [],
      release: null, auditEvents: [], transitions: [], gaps: [],
      auditHeadHash: 'a'.repeat(64), generatedAt: '2026-10-18T11:00:00Z',
    } as ComplianceTrace;
    const getTrace = vi.spyOn(auditApi, 'getTrace')
      .mockRejectedValueOnce(new Error('Trace gerade nicht erreichbar'))
      .mockResolvedValueOnce(trace);
    mount();
    expect(await screen.findByRole('alert')).toHaveTextContent('Trace gerade nicht erreichbar');
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
    expect(await screen.findByRole('button', { name: 'Trace herunterladen' })).toBeInTheDocument();
    expect(getTrace).toHaveBeenCalledTimes(2);
  });

  it('shows server errors instead of an empty trace', async () => {
    vi.spyOn(auditApi, 'getTrace').mockRejectedValue(new Error('Zugriff verweigert'));
    mount();
    expect(await screen.findByRole('alert')).toHaveTextContent('Zugriff verweigert');
    expect(screen.queryByText('Keine Lücken festgestellt.')).not.toBeInTheDocument();
  });
});
