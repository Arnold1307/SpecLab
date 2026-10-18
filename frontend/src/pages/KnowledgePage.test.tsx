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

    render(<KnowledgePage />);

    await waitFor(() => {
      expect(screen.getByText('Glossar')).toBeInTheDocument();
      expect(screen.getByText('Text · 120 Zeichen')).toBeInTheDocument();
    });
  });

  it('saves a text source with trimmed values and only when both fields are filled', async () => {
    vi.spyOn(knowledgeApi, 'listKnowledge').mockResolvedValue([]);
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
});
