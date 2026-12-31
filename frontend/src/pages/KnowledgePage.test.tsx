import { describe, it, expect, vi, beforeEach } from 'vitest';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';
import { useState, type ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import KnowledgePage from './KnowledgePage';
import * as knowledgeApi from '@/api/knowledgeApi';

vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: true }) }));
vi.mock('@/api/projectApi', () => ({ getProject: vi.fn(async () => ({ myRoles: ['PROJECT_ADMIN'] })) }));

// Mutable so a test can switch the active project and rerender the page.
const projectState = vi.hoisted(() => ({
  project: { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' },
}));
vi.mock('@/app/projectContext', () => ({
  useProject: () => ({ activeProject: projectState.project }),
}));

function Providers({ children }: { children: ReactNode }) {
  // Stable across rerenders, so the test wrapper does not recreate the query cache.
  const [client] = useState(() => new QueryClient({ defaultOptions: { queries: { retry: false } } }));
  return (
    <QueryClientProvider client={client}>
      <MemoryRouter>{children}</MemoryRouter>
    </QueryClientProvider>
  );
}

describe('KnowledgePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    projectState.project = { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' };
  });

  it('shows an empty state when the project has no sources', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([]);

    render(<KnowledgePage />, { wrapper: Providers });

    await waitFor(() => {
      expect(screen.getByText(/Noch keine aktiven Quellen/)).toBeInTheDocument();
    });
  });

  it('lists existing sources with their kind', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([
      {
        id: 'kb-1',
        title: 'Glossar-Begriffe',
        kind: 'GLOSSARY',
        fileName: null,
        sizeChars: 120,
        createdBy: 'lena',
        createdAt: '2026-10-18T10:00:00Z',
      },
    ]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([]);

    render(<KnowledgePage />, { wrapper: Providers });

    await waitFor(() => {
      expect(screen.getByText('Glossar-Begriffe')).toBeInTheDocument();
      expect(screen.getByText(/GLOSSARY/)).toBeInTheDocument();
      expect(screen.getByText(/von lena/)).toBeInTheDocument();
    });
  });

  it('drops a late answer for the previous project after switching projects', async () => {
    let answerProjectOne: (value: unknown) => void = () => {};
    const slowProjectOne = new Promise((resolve) => { answerProjectOne = resolve; });
    vi.spyOn(knowledgeApi, 'listKnowledge').mockImplementation((projectId: string) =>
      (projectId === 'proj-1' ? slowProjectOne : Promise.resolve([{ id: 'kb-2', title: 'Quelle Zwei', kind: 'GLOSSARY', fileName: null, sizeChars: 10, createdBy: 'lena', createdAt: '2026-10-18T10:00:00Z' }])) as never);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([]);

    const { rerender } = render(<KnowledgePage />, { wrapper: Providers });
    projectState.project = { id: 'proj-2', key: 'OTHER', name: 'Zweitprojekt' };
    rerender(<KnowledgePage />);

    expect(await screen.findByText('Quelle Zwei')).toBeInTheDocument();
    await act(async () => {
      answerProjectOne([{ id: 'kb-1', title: 'Quelle Eins', kind: 'GLOSSARY', fileName: null, sizeChars: 10, createdBy: 'lena', createdAt: '2026-10-18T10:00:00Z' }]);
      // Let the late promise chain finish before asserting.
      await new Promise((resolve) => setTimeout(resolve, 50));
    });
    expect(screen.queryByText('Quelle Eins')).not.toBeInTheDocument();
    expect(screen.getByText('Quelle Zwei')).toBeInTheDocument();
  });

  it('saves a text source with trimmed values and only when both fields are filled', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([]);
    const add = vi.spyOn(knowledgeApi, 'addKnowledgeText').mockResolvedValue({
      id: 'kb-2',
      title: 'Architektur',
      kind: 'TEXT',
      fileName: null,
      sizeChars: 10,
      createdBy: 'lena',
      createdAt: '2026-10-18T11:00:00Z',
    });

    render(<KnowledgePage />, { wrapper: Providers });

    const save = screen.getByRole('button', { name: 'Wissensquelle speichern' });
    expect(save).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Titel'), { target: { value: ' Architektur ' } });
    fireEvent.change(screen.getByLabelText('Inhalt'), { target: { value: ' Schichten ' } });
    expect(save).toBeEnabled();

    fireEvent.click(save);

    await waitFor(() => {
      expect(add).toHaveBeenCalledWith('proj-1', { title: 'Architektur', content: 'Schichten' });
    });
  });

  it('switches to released specs tab and displays merged specs with metadata and preview', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([
      {
        id: 'spec-1',
        title: 'Spec: Warenkorb (v1)',
        workItemId: 'wi-100',
        specVersionId: 'sv-100',
        releaseId: 'rel-100',
        mergeRequest: '!42',
        commitSha: 'c0ffee1234567890',
        createdAt: '2026-10-18T12:00:00Z',
      },
      {
        id: 'spec-2',
        title: 'Spec: Rabattcode (v2)',
        workItemId: 'wi-200',
        specVersionId: 'sv-200',
        releaseId: null,
        mergeRequest: '!99',
        commitSha: 'abcdef1234567890',
        createdAt: '2026-10-18T14:00:00Z',
      },
    ]);
    const getDetail = vi.spyOn(knowledgeApi, 'getKnowledge').mockResolvedValue({
      id: 'spec-1',
      title: 'Spec: Warenkorb (v1)',
      kind: 'SPEC',
      fileName: null,
      sizeChars: 50,
      createdBy: 'system',
      createdAt: '2026-10-18T12:00:00Z',
      content: '### Warenkorb Anforderungen\n\n- Rabatt ab 50 EUR',
    });

    render(<KnowledgePage />, { wrapper: Providers });

    // Check tab header has count
    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Freigegebene Specs/ })).toHaveTextContent('Freigegebene Specs (2)');
    });

    // Click on "Freigegebene Specs" tab
    fireEvent.click(screen.getByRole('tab', { name: /Freigegebene Specs/ }));

    // Verify both specs are rendered
    expect(screen.getByText('Spec: Warenkorb (v1)')).toBeInTheDocument();
    expect(screen.getByText('!42')).toBeInTheDocument();
    expect(screen.getByText('c0ffee12')).toBeInTheDocument();

    expect(screen.getByText('Spec: Rabattcode (v2)')).toBeInTheDocument();
    expect(screen.getByText('!99')).toBeInTheDocument();

    // Click "Version ansehen" for first spec
    const previewButtons = screen.getAllByRole('button', { name: /Version ansehen/ });
    fireEvent.click(previewButtons[0]);

    await waitFor(() => {
      expect(getDetail).toHaveBeenCalledWith('proj-1', 'spec-1');
      expect(screen.getByText(/Rabatt ab 50 EUR/)).toBeInTheDocument();
    });
  });

  it('switches to proposals tab, displays open proposals, and can accept or reject them', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([
      {
        id: 'prop-1',
        title: 'Java 21 Pattern Matching',
        kind: 'STANDARD',
        status: 'PROPOSED',
        fileName: null,
        sizeChars: 80,
        createdBy: 'tom',
        createdAt: '2026-10-18T15:00:00Z',
      },
    ]);
    const accept = vi.spyOn(knowledgeApi, 'acceptProposal').mockResolvedValue({
      id: 'prop-1',
      title: 'Java 21 Pattern Matching',
      kind: 'STANDARD',
      status: 'ACCEPTED',
      fileName: null,
      sizeChars: 80,
      createdBy: 'tom',
      createdAt: '2026-10-18T15:00:00Z',
    });
    const create = vi.spyOn(knowledgeApi, 'createProposal').mockResolvedValue({
      id: 'prop-2',
      title: 'Postgres Indexing',
      kind: 'STANDARD',
      status: 'PROPOSED',
      fileName: null,
      sizeChars: 40,
      createdBy: 'tom',
      createdAt: '2026-10-18T15:30:00Z',
    });

    render(<KnowledgePage />, { wrapper: Providers });

    // Proposals tab count
    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Vorschläge & Eingang/ })).toHaveTextContent('Vorschläge & Eingang (1)');
    });

    // Switch to proposals tab
    fireEvent.click(screen.getByRole('tab', { name: /Vorschläge & Eingang/ }));

    expect(screen.getByText('Java 21 Pattern Matching')).toBeInTheDocument();
    expect(screen.getByText(/Eingereicht von/)).toBeInTheDocument();

    // Accept proposal
    const acceptBtn = screen.getByRole('button', { name: /Annehmen/i });
    fireEvent.click(acceptBtn);

    await waitFor(() => {
      expect(accept).toHaveBeenCalledWith('proj-1', 'prop-1', undefined);
    });

    // Create a new proposal
    fireEvent.change(screen.getByLabelText('Titel des Vorschlags'), { target: { value: 'Postgres Indexing' } });
    fireEvent.change(screen.getByLabelText('Inhalt / Begründung'), { target: { value: 'BTree Indexes für Foreign Keys' } });
    fireEvent.click(screen.getByRole('button', { name: 'Vorschlag einreichen' }));

    await waitFor(() => {
      expect(create).toHaveBeenCalledWith('proj-1', {
        title: 'Postgres Indexing',
        kind: 'STANDARD',
        content: 'BTree Indexes für Foreign Keys',
      });
    });
  });

  it('shows the retro origin of a proposal', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listProposals').mockResolvedValue([
      {
        id: 'prop-9',
        title: 'Rundung auf Cent',
        kind: 'DECISION',
        status: 'PROPOSED',
        fileName: null,
        sizeChars: 40,
        createdBy: 'tom',
        createdAt: '2026-10-21T10:00:00Z',
        originRetroId: 'retro-1',
        originWorkItemKey: 'PROJ-347',
      },
    ]);
    render(<KnowledgePage />, { wrapper: Providers });
    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Vorschläge & Eingang/ })).toHaveTextContent('(1)');
    });
    fireEvent.click(screen.getByRole('tab', { name: /Vorschläge & Eingang/ }));
    expect(screen.getByText('Aus Retro zu PROJ-347')).toBeInTheDocument();
  });
});
