import { useState } from 'react';
import { CheckCircle2, AlertTriangle, Pencil } from 'lucide-react';
import type { DecisionView } from '@/api/types';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { Label } from '@/components/ui/label';

export function LiveSpecPanel({
  goal,
  decisions,
  editable,
  onEdit,
}: {
  goal: string;
  decisions: DecisionView[];
  editable: boolean;
  onEdit: (id: string, text: string) => Promise<unknown>;
}) {
  const [editing, setEditing] = useState<string | null>(null);
  const [draft, setDraft] = useState('');
  const decided = decisions.filter((d) => d.status === 'DECIDED');
  const open = decisions.filter((d) => d.status === 'OPEN');
  return (
    <section aria-label="Deine Spec entsteht" className="space-y-4 rounded-xl border border-border bg-card p-4">
      <p className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Deine Spec entsteht</p>
      <div>
        <h3 className="font-semibold">Ziel</h3>
        <p className="text-sm">{goal}</p>
      </div>
      <div>
        <h3 className="font-semibold">Entscheidungen</h3>
        {decided.length === 0 && <p className="text-sm text-muted-foreground">Noch keine – beantworte die erste Frage.</p>}
        <ul className="space-y-2">
          {decided.map((d) => (
            <li key={d.id} className="text-sm">
              {editing === d.id ? (
                <div className="space-y-1">
                  <Label htmlFor={`e-${d.id}`}>{d.topic}</Label>
                  <Textarea id={`e-${d.id}`} value={draft} onChange={(e) => setDraft(e.target.value)} rows={2} />
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      disabled={!draft.trim()}
                      onClick={async () => {
                        await onEdit(d.id!, draft.trim());
                        setEditing(null);
                      }}
                    >
                      Speichern
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => setEditing(null)}>
                      Abbrechen
                    </Button>
                  </div>
                </div>
              ) : (
                <div className="flex items-start gap-2">
                  <CheckCircle2 className="mt-0.5 size-4 text-success" aria-hidden />
                  <span className="flex-1">
                    <strong>{d.topic}:</strong> {d.text}
                  </span>
                  {editable && (
                    <button
                      type="button"
                      aria-label={`Entscheidung „${d.topic}“ ändern`}
                      onClick={() => {
                        setEditing(d.id!);
                        setDraft(d.text ?? '');
                      }}
                    >
                      <Pencil className="size-4 text-muted-foreground" aria-hidden />
                    </button>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
      </div>
      <div>
        <h3 className="font-semibold">Offene Punkte</h3>
        {open.length === 0 ? (
          <p className="text-sm text-muted-foreground">Keine.</p>
        ) : (
          <ul className="space-y-1">
            {open.map((d) => (
              <li key={d.id} className="flex items-start gap-2 rounded bg-open-bg p-2 text-sm text-open">
                <AlertTriangle className="mt-0.5 size-4" aria-hidden />{' '}
                <span>
                  <span className="sr-only">Offen: </span>
                  {d.text}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
