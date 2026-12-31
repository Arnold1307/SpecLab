import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { aiRequest } from '@/api/aiModels';
import { Button } from '@/components/ui/button';

type Review = { approvals?: { personaName?: string; verdict?: string; at?: string }[] };

function CopyBlock({ text, label }: { text: string; label: string }) {
  const [state, setState] = useState<'idle' | 'copied' | 'failed'>('idle');
  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      setState('copied');
      window.setTimeout(() => setState('idle'), 2000);
    } catch {
      setState('failed');
    }
  }
  return <div className="flex flex-wrap items-start gap-2">
    <pre className="min-w-0 flex-1 overflow-x-auto rounded bg-muted p-2 text-xs"><code>{text}</code></pre>
    <Button size="sm" variant="outline" onClick={copy}>{state === 'copied' ? 'Kopiert' : label}</Button>
    {state === 'failed' && <p role="alert" className="w-full text-xs text-destructive">Kopieren nicht möglich. Bitte den Text markieren.</p>}
  </div>;
}

/**
 * Das Paket factory-spec/v1 enthält keine Freigabenden. Ohne diese beiden Angaben meldet ReleaseProof
 * auch eine freigegebene Spec als Lücke.
 */
export function ReleaseEvidenceHint({ specId, versionNo, ticketKey }: {
  specId: string; versionNo: number; ticketKey: string;
}) {
  const review = useQuery({
    queryKey: ['spec-release-evidence', specId],
    queryFn: () => aiRequest<Review>(`/api/specs/${encodeURIComponent(specId)}/review`, undefined, 'GET'),
  });
  const approvals = (review.data?.approvals ?? [])
    .filter((a) => a.verdict === 'APPROVED')
    .map((a) => ({ ref: ticketKey, version: versionNo, by: a.personaName, at: a.at }));
  return <div className="space-y-2 rounded-lg border border-border p-3 text-sm">
    <h4 className="font-medium">Für den Release-Nachweis</h4>
    <p className="text-muted-foreground">Datei unter <code>specs/</code> im Code-Repository ablegen und jeden zugehörigen Commit so beenden:</p>
    <CopyBlock text={`Spec-Ref: ${ticketKey}`} label="Zeile kopieren" />
    {review.isPending ? <p role="status">Freigaben werden geladen …</p>
      : review.error ? <p role="alert" className="text-destructive">Freigaben nicht geladen: {review.error.message}</p>
        : approvals.length === 0 ? <p>Für diese Version ist keine Freigabe einer Person erfasst. Der Nachweis zeigt das als Lücke.</p>
          : <>
            <p className="text-muted-foreground">Freigaben in <code>specs/approvals.json</code> übernehmen; vorhandene Einträge behalten:</p>
            <CopyBlock text={JSON.stringify(approvals, null, 2)} label="Freigaben kopieren" />
          </>}
  </div>;
}
