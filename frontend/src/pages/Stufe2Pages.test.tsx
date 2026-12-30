import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import * as knowledgeApi from '@/api/knowledgeApi';
import AcceptancesPage from './AcceptancesPage';
import AskCodePage from './AskCodePage';
import VersionsPage from './VersionsPage';

vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({
    persona: { id: 'sarah', name: 'Sarah', role: 'QA', avatarColor: '#10b981' },
  }),
}));

vi.mock('@/app/ProjectProvider', () => ({
  useProjectOptional: () => ({
    activeProject: { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' },
  }),
}));

vi.mock('@/api/knowledgeApi', () => ({
  askProject: vi.fn().mockResolvedValue({
    question: 'Wie funktioniert die Payment Retry-Logik?',
    answer: 'Die Klasse Payment implementiert bis zu 3 Versuche.',
    sources: ['Payment.java:L12-45'],
    model: 'scripted',
    durationMs: 12,
  }),
  listReleasedSpecs: vi.fn().mockResolvedValue([]),
}));

const mutateAccept = vi.fn().mockResolvedValue([]);
const mutateAsk = vi.fn().mockResolvedValue({
  question: 'Wie funktioniert die Payment Retry-Logik?',
  answer: 'Die Klasse Payment implementiert bis zu 3 Versuche.',
  sources: ['Payment.java:L12-45'],
  model: 'scripted',
  durationMs: 12,
});
const mutateArchive = vi.fn().mockResolvedValue([]);

function renderWithProviders(ui: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
}

vi.mock('@/api/hooks', () => ({
  useBoard: () => ({
    data: {
      columns: [
        {
          stage: 'STAGING',
          label: 'Dev-Staging',
          jiraStatus: 'In Review',
          cards: [{ key: 'PROJ-347', title: 'Payment-Retry', priority: 'HIGH', type: 'FEATURE' }],
        },
      ],
      counts: { all: 1, features: 1, incidents: 0 },
    },
  }),
  useWorkItem: () => ({
    data: {
      id: 'item-1',
      key: 'PROJ-347',
      title: 'Payment-Retry',
      stage: 'STAGING',
    },
  }),
  useInbox: () => ({
    data: [
      {
        workItemId: 'item-1',
        key: 'PROJ-347',
        title: 'Payment-Retry',
        taskType: 'GATE_2_ACCEPTANCE',
        actionLabel: 'QA-Abnahme erforderlich',
        currentStage: 'IN_ACCEPTANCE',
        updatedAt: '2026-09-25T10:00:00Z',
      },
    ],
  }),
  useSpec: () => ({
    data: {
      id: 'spec-12345678',
      workItemKey: 'PROJ-347',
      versionNo: 1,
      status: 'APPROVED',
    },
  }),
  useAcceptances: () => ({
    data: [
      {
        id: 'acc-1',
        specVersionId: 'spec-12345678',
        role: 'RE',
        persona: { id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#6366f1' },
        status: 'ACCEPTED',
        acceptedAt: '2026-09-25T10:00:00Z',
        retestReason: null,
        comment: 'Fachlich abgenommen',
      },
    ],
  }),
  useRecordAcceptance: () => ({ mutateAsync: mutateAccept, isPending: false }),
  useRequestRetest: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useAskTheCode: () => ({ mutateAsync: mutateAsk, isPending: false }),
  useChangelog: () => ({
    data: [
      {
        id: 'cl-1',
        entryType: 'NEW_FEATURE',
        entryTypeLabel: 'Neues Feature',
        title: 'Initiale Archivierung',
        description: 'v1 archiviert',
        changedBy: null,
        changedAt: '2026-09-25T10:00:00Z',
      },
    ],
  }),
  useReleaseDemoStatus: () => ({
    data: [
      {
        id: 'dp-1',
        phase: 'DEMO_READY',
        phaseLabel: 'Demo bereit',
        startedAt: '2026-09-25T10:00:00Z',
        completedAt: '2026-09-25T10:05:00Z',
        simulatorNotes: 'Alle Checks grün',
        completed: true,
      },
    ],
  }),
  useStartDemoSimulation: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useReleaseToProd: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useArchiveSpec: () => ({ mutateAsync: mutateArchive, isPending: false }),
}));

describe('Stufe 2 Pages', () => {
  it('renders AcceptancesPage with inbox and acceptance cards', () => {
    renderWithProviders(<AcceptancesPage />);
    expect(screen.getByRole('heading', { name: /Abnahmen \(Gate 2\)/i })).toBeInTheDocument();
    expect(screen.getByText(/Wartet auf deine Abnahme/i)).toBeInTheDocument();
    expect(screen.getByText('Fachlich abgenommen')).toBeInTheDocument();
  });

  it('renders AskCodePage and submits question', async () => {
    renderWithProviders(<AskCodePage />);
    expect(screen.getByRole('heading', { name: /Code & Wissensbasis/i })).toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: /Frage zum Projekt/i }), {
      target: { value: 'Wie funktioniert die Payment Retry-Logik?' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Fragen' }));
    await waitFor(() => {
      expect(knowledgeApi.askProject).toHaveBeenCalledWith(
        'proj-1',
        expect.objectContaining({ question: 'Wie funktioniert die Payment Retry-Logik?' })
      );
      expect(screen.getByText('Die Klasse Payment implementiert bis zu 3 Versuche.')).toBeInTheDocument();
    });
  });

  it('renders VersionsPage with release card and changelog', () => {
    renderWithProviders(<VersionsPage />);
    expect(screen.getByRole('heading', { name: /Versionen, Releases & Archiv/i })).toBeInTheDocument();
    expect(screen.getByText('Initiale Archivierung')).toBeInTheDocument();
    expect(screen.getByText('Alle Checks grün')).toBeInTheDocument();
  });
});
