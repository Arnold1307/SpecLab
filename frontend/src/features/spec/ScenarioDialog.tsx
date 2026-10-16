import { useState } from 'react';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import type { ApiError } from '@/api/problem';

export type ScenarioForm = {
  id?: string;
  requirementId: string;
  title: string;
  given: string;
  when: string;
  then: string;
};

export function ScenarioDialog({
  initial,
  onClose,
  onSave,
}: {
  initial: ScenarioForm | null;
  onClose: () => void;
  onSave: (f: ScenarioForm) => Promise<unknown>;
}) {
  const [f, setF] = useState<ScenarioForm | null>(initial);
  const [err, setErr] = useState<ApiError | null>(null);
  if (!initial) return null;
  const form = f ?? initial;
  const field = (k: keyof ScenarioForm, label: string, multiline = true) => (
    <div>
      <Label htmlFor={`sc-${k}`}>{label}</Label>
      {multiline ? (
        <Textarea
          id={`sc-${k}`}
          rows={2}
          value={form[k] ?? ''}
          onChange={(e) => setF({ ...form, [k]: e.target.value })}
          aria-invalid={!!err?.fields?.[k]}
        />
      ) : (
        <Input
          id={`sc-${k}`}
          value={form[k] ?? ''}
          onChange={(e) => setF({ ...form, [k]: e.target.value })}
          aria-invalid={!!err?.fields?.[k]}
        />
      )}
      {err?.fields?.[k] && <p className="text-sm text-danger">{err.fields[k]}</p>}
    </div>
  );
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{form.id ? 'Szenario bearbeiten' : 'Szenario hinzufügen'}</DialogTitle>
        </DialogHeader>
        <div className="space-y-3">
          {field('title', 'Titel', false)}
          {field('given', 'Angenommen')}
          {field('when', 'Wenn')}
          {field('then', 'Dann')}
        </div>
        <DialogFooter>
          <Button variant="ghost" onClick={onClose}>
            Abbrechen
          </Button>
          <Button
            onClick={async () => {
              try {
                await onSave(form);
                onClose();
              } catch (e) {
                setErr(e as ApiError);
              }
            }}
          >
            Speichern
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
