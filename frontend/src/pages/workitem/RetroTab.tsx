import { useState } from 'react';
import { Link } from 'react-router';
import { useSpec } from '@/api/hooks';
import { useRetros, useStartRetro, type ProposalState, type RetroView } from '@/api/retroApi';
import { useModelSelectionPending } from '@/api/aiModels';
import { ModelSelector } from '@/features/ai/ModelSelector';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { useItemContext } from './WorkItemLayout';

const MAX_NOTES = 5;

const STATE_TEXT: Record<ProposalState, string> = {
  OPEN: 'Vorschlag offen',
  ALREADY_PROPOSED: 'bereits vorgeschlagen',
  ACCEPTED: 'angenommen',
  GONE: 'abgelehnt oder entfernt',
};

interface NoteDraft {
  text: string;
  source: string;
}

function RetroCard({ retro }: { retro: RetroView }) {
  const [open, setOpen] = useState(false);
  const panelId = `retro-notes-${retro.id}`;
  return (
    <li className="space-y-3 rounded-lg border border-border bg-card p-4">
      <div className="text-xs text-muted-foreground">
        {new Date(retro.createdAt).toLocaleDateString('de-DE')} · {retro.startedByName} · {retro.model}
      </div>
      {retro.notes.length > 0 && (
        <div>
          <button
            type="button"
            className="text-xs font-medium underline"
            aria-expanded={open}
            aria-controls={panelId}
            onClick={() => setOpen((o) => !o)}
          >
            Externe Rückmeldungen ({retro.notes.length})
          </button>
          {open && (
            <ul id={panelId} className="mt-2 list-disc space-y-1 pl-5 text-xs">
              {retro.notes.map((n, i) => (
                <li key={n.id ?? i}>
                  {n.text}
                  {n.source ? <span className="text-muted-foreground"> ({n.source})</span> : null}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
      <ul className="space-y-3">
        {retro.findings.map((f) => (
          <li key={f.id} className="space-y-1 text-sm">
            <p>{f.text}</p>
            {f.refs.length > 0 && (
              <ul className="flex flex-wrap gap-2 text-xs text-muted-foreground">
                {f.refs.map((r) => (
                  <li key={r.ref} className="rounded border border-border px-1.5 py-0.5">{r.label}</li>
                ))}
              </ul>
            )}
            {f.proposal && (
              <p className="flex flex-wrap items-center gap-2 text-xs">
                <span className="font-medium">{f.proposal.title}</span>
                <span>{STATE_TEXT[f.proposal.state]}</span>
                <Link to="/wissen" className="underline">Zur Wissensbasis</Link>
              </p>
            )}
          </li>
        ))}
      </ul>
    </li>
  );
}

export default function RetroTab() {
  const { item } = useItemContext();
  const key = item.key ?? '';
  const { data: spec } = useSpec(key);
  const { data: retros = [] } = useRetros(key);
  const start = useStartRetro(key);
  const modelSaving = useModelSelectionPending();
  const [notes, setNotes] = useState<NoteDraft[]>([]);
  const [error, setError] = useState<string | null>(null);

  const hasApproved = !!spec?.versions?.some((v) => v.status === 'APPROVED');

  const update = (i: number, patch: Partial<NoteDraft>) =>
    setNotes((ns) => ns.map((n, idx) => (idx === i ? { ...n, ...patch } : n)));

  async function handleStart() {
    setError(null);
    const payload = notes
      .filter((n) => n.text.trim())
      .map((n) => (n.source.trim() ? { text: n.text.trim(), source: n.source.trim() } : { text: n.text.trim() }));
    try {
      await start.mutateAsync({ notes: payload });
      setNotes([]);
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <div className="space-y-4">
      <h2 className="text-lg font-semibold">Retro</h2>

      <section aria-label="Retro starten" className="space-y-3 rounded-lg border border-border bg-card p-4">
        <ModelSelector purpose="RETRO" disabled={start.isPending} />
        {notes.map((n, i) => (
          <div key={i} className="grid gap-2 sm:grid-cols-3">
            <div className="space-y-1 sm:col-span-2">
              <Label htmlFor={`retro-note-${i}`}>Rückmeldung</Label>
              <Textarea
                id={`retro-note-${i}`}
                rows={2}
                maxLength={4000}
                value={n.text}
                onChange={(e) => update(i, { text: e.target.value })}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor={`retro-source-${i}`}>Quelle (optional)</Label>
              <Input id={`retro-source-${i}`} maxLength={500} value={n.source} onChange={(e) => update(i, { source: e.target.value })} />
            </div>
          </div>
        ))}
        <div className="flex flex-wrap gap-2">
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={notes.length >= MAX_NOTES || start.isPending}
            onClick={() => setNotes((ns) => [...ns, { text: '', source: '' }])}
          >
            Externe Rückmeldung hinzufügen
          </Button>
          <Button type="button" size="sm" disabled={!hasApproved || start.isPending || modelSaving} onClick={handleStart}>
            Retro starten
          </Button>
        </div>
        {!hasApproved && (
          <p className="text-xs text-muted-foreground">
            Eine Retro ist möglich, sobald eine Spec-Version freigegeben ist.
          </p>
        )}
        {start.isPending && <p role="status" className="text-sm">Die KI wertet die Spur aus …</p>}
        {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
      </section>

      {retros.length === 0 ? (
        <p className="text-sm text-muted-foreground">Noch keine Retro.</p>
      ) : (
        <ul className="space-y-3">
          {retros.map((r) => (
            <RetroCard key={r.id} retro={r} />
          ))}
        </ul>
      )}
    </div>
  );
}
