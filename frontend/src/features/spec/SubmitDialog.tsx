import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { useState } from 'react';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import type { QualityReport } from '@/api/types';

/** Same minimum as the backend (SpecService.MIN_OVERRIDE_REASON_LENGTH). */
const MIN_REASON_LENGTH = 10;

export function SubmitDialog({
  open,
  report,
  openPoints,
  onCancel,
  onConfirm,
  busy,
}: {
  open: boolean;
  report?: QualityReport;
  openPoints: string[];
  onCancel: () => void;
  onConfirm: (reason: string) => void;
  busy: boolean;
}) {
  const [reason, setReason] = useState('');
  const hints = report?.checks?.filter((c) => c.level !== 'GREEN') ?? [];
  const reasonOk = reason.trim().length >= MIN_REASON_LENGTH;
  return (
    <Dialog open={open} onOpenChange={(o) => !o && onCancel()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Trotz Hinweisen einreichen?</DialogTitle>
          <DialogDescription>RE und Dev sehen diese Hinweise oben in der Freigabe.</DialogDescription>
        </DialogHeader>
        <ul className="list-disc space-y-1 pl-5 text-sm">
          {hints.map((c) => (
            <li key={c.code}>
              <strong>{c.label}:</strong> {c.reason}
            </li>
          ))}
          {openPoints.map((p) => (
            <li key={p}>Offener Punkt: {p}</li>
          ))}
        </ul>
        <div className="space-y-1">
          <Label htmlFor="submit-override-reason">Begründung für die Einreichung</Label>
          <Textarea
            id="submit-override-reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="Warum ist die Spec trotz der Hinweise bereit für die Freigabe?"
            aria-describedby="submit-override-hint"
          />
          <p id="submit-override-hint" className="text-xs text-muted-foreground">
            Mindestens {MIN_REASON_LENGTH} Zeichen. Die Begründung wird im Audit-Log festgehalten.
          </p>
        </div>
        <DialogFooter>
          <Button variant="ghost" onClick={onCancel}>
            Noch nicht
          </Button>
          <Button onClick={() => onConfirm(reason.trim())} disabled={busy || !reasonOk}>
            Trotzdem einreichen
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
