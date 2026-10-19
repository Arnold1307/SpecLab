import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import KnowledgePage from './KnowledgePage';
import * as knowledgeApi from '@/api/knowledgeApi';

vi.mock('@/app/ProjectProvider', () => ({
  useProject: () => ({
    activeProject: { id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' },
  }),
}));

describe('KnowledgePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows an empty state when the project has no sources', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);

    render(<KnowledgePage />);

    await waitFor(() => {
      expect(screen.getByText('Noch keine Quellen. Lege einen Text an oder lade eine Datei hoch.')).toBeInTheDocument();
    });
  });

  it('lists existing sources with their kind', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([
      {
        id: 'kb-1',
        title: 'Glossar',
        kind: 'TEXT',
        fileName: null,
        sizeChars: 120,
        createdBy: 'lena',
        createdAt: '2026-10-18T10:00:00Z',
      },
    ]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);

    render(<KnowledgePage />);

    await waitFor(() => {
      expect(screen.getByText('Glossar')).toBeInTheDocument();
      expect(screen.getByText('Text · 120 Zeichen')).toBeInTheDocument();
    });
  });

  it('saves a text source with trimmed values and only when both fields are filled', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
    vi.spyOn(knowledgeApi, 'listReleasedSpecs').mockResolvedValue([]);
    const add = vi.spyOn(knowledgeApi, 'addKnowledgeText').mockResolvedValue({
      id: 'kb-2',
      title: 'Architektur',
      kind: 'TEXT',
      fileName: null,
      sizeChars: 10,
      createdBy: 'lena',
      createdAt: '2026-10-18T11:00:00Z',
    });

    render(<KnowledgePage />);

    const save = screen.getByRole('button', { name: 'Text speichern' });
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

    render(<KnowledgePage />);

    // Check tab header has count
    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Freigegebene Specs/ })).toHaveTextContent('Freigegebene Specs (2)');
    });

    // Click on "Freigegebene Specs" tab
    fireEvent.click(screen.getByRole('tab', { name: /Freigegebene Specs/ }));

    // Verify both specs are rendered
    expect(screen.getByText('Spec: Warenkorb (v1)')).toBeInTheDocument();
    expect(screen.getByText('Veröffentlicht')).toBeInTheDocument();
    expect(screen.getByText('!42')).toBeInTheDocument();
    expect(screen.getByText('c0ffee1')).toBeInTheDocument();

    expect(screen.getByText('Spec: Rabattcode (v2)')).toBeInTheDocument();
    expect(screen.getByText('Gemergt, noch keinem Release zugeordnet')).toBeInTheDocument();
    expect(screen.getByText('!99')).toBeInTheDocument();

    // Click "Spec anzeigen" for first spec
    const previewButtons = screen.getAllByRole('button', { name: /Spec anzeigen/ });
    fireEvent.click(previewButtons[0]);

    await waitFor(() => {
      expect(getDetail).toHaveBeenCalledWith('proj-1', 'spec-1');
      expect(screen.getByText(/Rabatt ab 50 EUR/)).toBeInTheDocument();
    });
  });
});
