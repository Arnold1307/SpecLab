import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import ReactMarkdown from 'react-markdown';
import { aiRequest } from '@/api/aiModels';
import { apiFetch } from '@/api/client';
import { toApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';

type Handoff = { specVersionId: string; versionNo: number; ticketKey: string; markdown: string; files: { path?: string; content?: string }[] };

export function SpecHandoff({ specId, versionNo, ticketKey }: { specId: string; versionNo: number; ticketKey: string }) {
  const [open, setOpen] = useState(false);
  const handoff = useQuery({ queryKey: ['spec-handoff', specId], enabled: open,
    queryFn: () => aiRequest<Handoff>(`/api/specs/${encodeURIComponent(specId)}/handoff`, undefined, 'GET'),
  });
  const download = useMutation({ mutationFn: async () => {
    const response = await apiFetch(`/api/specs/${encodeURIComponent(specId)}/export`);
    if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
    const url = URL.createObjectURL(await response.blob());
    const link = document.createElement('a');
    link.href = url;
    link.download = `spec-${ticketKey.replace(/[^a-zA-Z0-9._-]/g, '-')}-v${versionNo}.zip`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  } });
  return <section aria-label="Spec-Übergabe" className="space-y-3 rounded-xl border border-border bg-card p-4">
    <h2 className="font-semibold">Spec-Übergabe · v{versionNo}</h2>
    <p className="text-sm text-muted-foreground">Lade diese freigegebene Spec-Version mit Szenarien und Kontext als Markdown-Paket herunter. Der Entwickler übernimmt sie in sein lokales Werkzeug.</p>
    <div className="flex flex-wrap gap-2">
      <Button onClick={() => download.mutate()} disabled={download.isPending}>{download.isPending ? 'Export wird geladen …' : 'Markdown-Paket herunterladen'}</Button>
      <Button variant="outline" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Übergabe schließen' : 'Übergabe ansehen'}</Button>
    </div>
    {download.error && <p role="alert" className="text-sm text-destructive">{download.error.message}</p>}
    {open && <div className="space-y-2">
      {handoff.isPending ? <p role="status">Übergabe wird geladen …</p> : handoff.error ? <p role="alert" className="text-sm text-destructive">{handoff.error.message}</p>
        : handoff.data && <>
          <p className="break-all text-xs text-muted-foreground">Spec-Version: {handoff.data.specVersionId} · v{handoff.data.versionNo}</p>
          <ul className="text-xs">{handoff.data.files.map((file, i) => <li key={i}>{file.path}</li>)}</ul>
          <div className="prose prose-sm max-h-96 max-w-none overflow-auto rounded bg-muted p-3"><ReactMarkdown>{handoff.data.markdown}</ReactMarkdown></div>
        </>}
    </div>}
  </section>;
}
