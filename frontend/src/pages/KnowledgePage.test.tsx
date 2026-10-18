import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import KnowledgePage from './KnowledgePage';
import * as knowledgeApi from '@/api/knowledgeApi';
import { usePersona } from '@/app/PersonaProvider';

vi.mock('@/app/PersonaProvider', () => ({ usePersona: vi.fn() }));

const readme = { path: 'README.md', title: 'SpecLab – Prototyp', contentHash: 'aaaaaaaaaaaa', status: 'NEW' as const };
const operations = { path: 'docs/08-operations.md', title: 'Betrieb', contentHash: 'bbbbbbbbbbbb', status: 'CURRENT' as const };

function mount() {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><KnowledgePage /></QueryClientProvider>);
}

describe('KnowledgePage', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(usePersona).mockReturnValue({ admin: true } as ReturnType<typeof usePersona>);
    vi.spyOn(knowledgeApi, 'listKnowledgeDocuments').mockResolvedValue([readme, operations]);
    vi.spyOn(knowledgeApi, 'getKnowledgeDocument').mockResolvedValue({ ...readme, contentMd: '# SpecLab – Prototyp\n\nStart mit Docker.' });
  });

  it('lists repository documents with their status and previews the selected one', async () => {
    mount();
    expect(await screen.findByRole('button', { name: /SpecLab – Prototyp/ })).toBeInTheDocument();
    expect(screen.getByText('Neu')).toBeInTheDocument();
    expect(screen.getByText('Aktuell')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /SpecLab – Prototyp/ }));
    expect(await screen.findByText('Start mit Docker.')).toBeInTheDocument();
  });

  it('imports the selected document into the knowledge base', async () => {
    const importDocs = vi.spyOn(knowledgeApi, 'importKnowledgeDocuments').mockResolvedValue([{ ...readme, status: 'CURRENT' }]);
    mount();
    fireEvent.click(await screen.findByRole('button', { name: /SpecLab – Prototyp/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'In Wissensbasis übernehmen' }));
    await waitFor(() => expect(importDocs).toHaveBeenCalledWith(['README.md']));
    expect(await screen.findByText('1 Dokument(e) in der Wissensbasis aktualisiert.')).toBeInTheDocument();
  });

  it('offers no import to ordinary users', async () => {
    vi.mocked(usePersona).mockReturnValue({ admin: false } as ReturnType<typeof usePersona>);
    mount();
    fireEvent.click(await screen.findByRole('button', { name: /SpecLab – Prototyp/ }));
    await screen.findByText('Start mit Docker.');
    expect(screen.queryByRole('button', { name: 'In Wissensbasis übernehmen' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Alle neuen und veralteten übernehmen/ })).not.toBeInTheDocument();
  });
});
