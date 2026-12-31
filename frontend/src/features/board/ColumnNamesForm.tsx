import { useState, type FormEvent } from 'react';
import { toast } from 'sonner';
import { useRenameStageLabel, type StageLabelColumn } from '@/api/stageLabelApi';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

/** Spaltennamen des Boards umbenennen. Die Phasen bleiben, nur die Bezeichnung ändert sich. Leer = Standard. */
export function ColumnNamesForm({ projectId, columns, onDone }: { projectId: string; columns: StageLabelColumn[]; onDone: () => void }) {
  const rename = useRenameStageLabel(projectId);
  const [values, setValues] = useState<Record<string, string>>(() =>
    Object.fromEntries(columns.map((c) => [c.stage, c.label])),
  );

  async function save(e: FormEvent) {
    e.preventDefault();
    const changed = columns.filter((c) => (values[c.stage] ?? '').trim() !== c.label);
    try {
      for (const c of changed) {
        await rename.mutateAsync({ stage: c.stage, label: (values[c.stage] ?? '').trim() });
      }
      toast.success(changed.length === 0 ? 'Nichts geändert' : 'Spaltennamen gespeichert');
      onDone();
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <form onSubmit={save} aria-label="Spaltennamen" className="grid gap-3 rounded-xl border border-border bg-card p-4 md:grid-cols-3">
      {columns.map((c) => (
        <div key={c.stage}>
          <Label htmlFor={`col-${c.stage}`}>Standard: {c.defaultLabel}</Label>
          <Input
            id={`col-${c.stage}`}
            maxLength={40}
            value={values[c.stage] ?? ''}
            placeholder={c.defaultLabel}
            onChange={(e) => setValues((v) => ({ ...v, [c.stage]: e.target.value }))}
          />
        </div>
      ))}
      <div className="md:col-span-3 flex gap-2">
        <Button type="submit" disabled={rename.isPending}>Speichern</Button>
        <p className="self-center text-xs text-muted-foreground">Leer lassen setzt den Standardnamen zurück.</p>
      </div>
    </form>
  );
}
