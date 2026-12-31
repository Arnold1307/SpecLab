import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import ReactMarkdown from 'react-markdown';
import { aiRequest } from '@/api/aiModels';
import { apiFetch } from '@/api/client';
import { toApiError, type ProblemBody } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { ReleaseEvidenceHint } from './ReleaseEvidenceHint';

type Handoff = { specVersionId: string; versionNo: number; ticketKey: string; markdown: string; files: { path?: string; content?: string }[] };
type FactoryProblem = ProblemBody & { errors?: { path: string; message: string }[] };
type FactoryOutcome =
  | { kind: 'delivered'; sha256: string }
  | { kind: 'invalid'; errors: { path: string; message: string }[] };

function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function SpecHandoff({ specId, versionNo, ticketKey, factoryExport = false }: {
  specId: string; versionNo: number; ticketKey: string; factoryExport?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const safeKey = ticketKey.replace(/[^a-zA-Z0-9._-]/g, '-');
  const handoff = useQuery({ queryKey: ['spec-handoff', specId], enabled: open,
    queryFn: () => aiRequest<Handoff>(`/api/specs/${encodeURIComponent(specId)}/handoff`, undefined, 'GET'),
  });
  const download = useMutation({ mutationFn: async () => {
    const response = await apiFetch(`/api/specs/${encodeURIComponent(specId)}/export`);
    if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
    saveBlob(await response.blob(), `spec-${safeKey}-v${versionNo}.zip`);
  } });
  const factory = useMutation({ mutationFn: async (): Promise<FactoryOutcome> => {
    const response = await apiFetch(`/api/specs/${encodeURIComponent(specId)}/factory-spec`);
    if (response.status === 422) {
      const body = (await response.json().catch(() => ({}))) as FactoryProblem;
      return { kind: 'invalid', errors: body.errors ?? [] };
    }
    if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
    const sha256 = response.headers.get('X-Factory-Spec-Hash') ?? '';
    saveBlob(await response.blob(), `spec-${safeKey}-v${versionNo}.factory-spec.md`);
    return { kind: 'delivered', sha256 };
  } });
  return <section aria-label="Spec-Übergabe" className="space-y-3 rounded-xl border border-border bg-card p-4">
    <h2 className="font-semibold">Spec-Übergabe · v{versionNo}</h2>
    <p className="text-sm text-muted-foreground">Lade diese freigegebene Spec-Version mit Szenarien und Kontext als Markdown-Paket herunter. Der Entwickler übernimmt sie in sein lokales Werkzeug.</p>
    <div className="flex flex-wrap gap-2">
      <Button onClick={() => download.mutate()} disabled={download.isPending}>{download.isPending ? 'Export wird geladen …' : 'Markdown-Paket herunterladen'}</Button>
      <Button variant="outline" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Übergabe schließen' : 'Übergabe ansehen'}</Button>
    </div>
    {download.error && <p role="alert" className="text-sm text-destructive">{download.error.message}</p>}

    {factoryExport && <div className="space-y-2 border-t border-border pt-3">
      <h3 className="text-sm font-medium">Übergabepaket für externe Werkzeuge (factory-spec/v1)</h3>
      <p className="text-sm text-muted-foreground">Erzeugt die gemeinsame Markdown-Datei im Format factory-spec/v1. Sie wird vor dem Download geprüft; ein ungültiges Paket wird nicht geliefert.</p>
      <Button variant="outline" onClick={() => factory.mutate()} disabled={factory.isPending}>
        {factory.isPending ? 'Paket wird geprüft …' : 'Paket erzeugen'}
      </Button>
      {factory.data?.kind === 'delivered' && <p role="status" className="text-sm">
        Paket erzeugt. Prüfsumme <span className="break-all font-mono text-xs">{factory.data.sha256}</span>
      </p>}
      {factory.data?.kind === 'delivered' && <ReleaseEvidenceHint specId={specId} versionNo={versionNo} ticketKey={ticketKey} />}
      {factory.data?.kind === 'invalid' && <div role="alert" className="space-y-1 text-sm text-destructive">
        <p>Das Paket ist ungültig und wurde nicht geliefert. Bitte die Spec korrigieren:</p>
        <ul className="list-disc pl-5 text-xs">
          {factory.data.errors.map((e, i) => <li key={i}><span className="font-mono">{e.path || '/'}</span>: {e.message}</li>)}
        </ul>
      </div>}
      {factory.error && <p role="alert" className="text-sm text-destructive">{factory.error.message}</p>}
    </div>}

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
