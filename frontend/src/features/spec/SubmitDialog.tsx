import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import type { QualityReport } from '@/api/types';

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
  onConfirm: () => void;
  busy: boolean;
}) {
  const hints = report?.checks?.filter((c) => c.level !== 'GREEN') ?? [];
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
        <DialogFooter>
          <Button variant="ghost" onClick={onCancel}>
            Noch nicht
          </Button>
          <Button onClick={onConfirm} disabled={busy}>
            Trotzdem einreichen
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
