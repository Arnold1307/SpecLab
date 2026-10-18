import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import ReactMarkdown from 'react-markdown';
import { BookOpen } from 'lucide-react';
import { Button } from '@/components/ui/button';
import {
  getKnowledgeDocument,
  importKnowledgeDocuments,
  listKnowledgeDocuments,
  type KnowledgeEntry,
  type KnowledgeStatus,
} from '@/api/knowledgeApi';
import { usePersona } from '@/app/PersonaProvider';

const STATUS_LABEL: Record<KnowledgeStatus, string> = { NEW: 'Neu', CURRENT: 'Aktuell', OUTDATED: 'Veraltet' };
const STATUS_CLASS: Record<KnowledgeStatus, string> = {
  NEW: 'bg-warning-bg text-warning',
  CURRENT: 'bg-success-bg text-success',
  OUTDATED: 'bg-danger-bg text-danger',
};

/** Dokumente, die noch nicht oder nicht mehr im Stand des Repositorys in der Wissensbasis stehen. */
const needsImport = (entry: KnowledgeEntry) => entry.status !== 'CURRENT';

export default function KnowledgePage() {
  const { admin } = usePersona();
  const queryClient = useQueryClient();
  const [selected, setSelected] = useState<string | null>(null);
  const documents = useQuery({ queryKey: ['knowledge', 'documents'], queryFn: listKnowledgeDocuments });
  const content = useQuery({
    queryKey: ['knowledge', 'document', selected],
    queryFn: () => getKnowledgeDocument(selected!),
    enabled: selected !== null,
  });
  const importer = useMutation({
    mutationFn: (paths: string[]) => importKnowledgeDocuments(paths),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['knowledge'] }),
  });

  const entries = documents.data ?? [];
  const selectedEntry = entries.find(entry => entry.path === selected);
  const pendingPaths = entries.filter(needsImport).map(entry => entry.path);

  return <div className="space-y-5">
    <header className="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h1 className="flex items-center gap-2 text-2xl font-semibold"><BookOpen className="size-6" aria-hidden /> Wissensbasis</h1>
        <p className="text-sm text-muted-foreground">Markdown-Dokumente aus dem Repository. Übernommene Dokumente fließen in die Fragen an den Code ein.</p>
      </div>
      {admin && <Button disabled={importer.isPending || pendingPaths.length === 0} onClick={() => importer.mutate(pendingPaths)}>
        {importer.isPending ? 'Übernahme läuft …' : `Alle neuen und veralteten übernehmen (${pendingPaths.length})`}
      </Button>}
    </header>

    {importer.isSuccess && <p role="status">{importer.data.length} Dokument(e) in der Wissensbasis aktualisiert.</p>}
    {(documents.error || importer.error || content.error) && <p role="alert">{(documents.error || importer.error || content.error)?.message}</p>}
    {documents.isLoading && <p role="status">Dokumente werden geladen …</p>}
    {documents.isSuccess && entries.length === 0 && <p>Im Repository wurden keine Markdown-Dateien gefunden.</p>}

    <div className="grid gap-5 md:grid-cols-[18rem_1fr]">
      <ul aria-label="Repository-Dokumente" className="space-y-1">
        {entries.map(entry => <li key={entry.path}>
          <button type="button" aria-pressed={entry.path === selected} onClick={() => setSelected(entry.path)}
            className={`flex w-full flex-col gap-1 rounded-lg px-3 py-2 text-left text-sm ${entry.path === selected ? 'bg-secondary font-medium' : 'hover:bg-muted'}`}>
            <span className="flex items-center justify-between gap-2">
              <span className="truncate">{entry.title}</span>
              <span className={`shrink-0 rounded-full px-2 text-xs font-semibold ${STATUS_CLASS[entry.status]}`}>{STATUS_LABEL[entry.status]}</span>
            </span>
            <code className="truncate text-xs text-muted-foreground">{entry.path}</code>
          </button>
        </li>)}
      </ul>

      <section aria-label="Dokumentvorschau" className="min-w-0">
        {!selectedEntry && <p className="text-muted-foreground">Ein Dokument auswählen, um es anzusehen.</p>}
        {selectedEntry && <>
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
            <code className="break-all text-sm">{selectedEntry.path}</code>
            {admin && needsImport(selectedEntry) && <Button disabled={importer.isPending} onClick={() => importer.mutate([selectedEntry.path])}>
              {selectedEntry.status === 'OUTDATED' ? 'Aktualisieren' : 'In Wissensbasis übernehmen'}
            </Button>}
            {selectedEntry.status === 'CURRENT' && <span className="text-sm text-muted-foreground">Aktuell in der Wissensbasis</span>}
          </div>
          {content.isLoading && <p role="status">Dokument wird geladen …</p>}
          {content.data && <article className="prose prose-sm max-w-none">
            <ReactMarkdown>{content.data.contentMd}</ReactMarkdown>
          </article>}
        </>}
      </section>
    </div>
  </div>;
}
