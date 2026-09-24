import { useState } from 'react';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

export function ReasonDialog({ open, onCancel, onConfirm }: { open: boolean; onCancel: () => void; onConfirm: (reason: string) => void }) {
  const [reason, setReason] = useState('');
  return (
    <Dialog open={open} onOpenChange={(o) => !o && onCancel()}>
      <DialogContent>
        <DialogHeader><DialogTitle>Einen Schritt zurück – warum?</DialogTitle></DialogHeader>
        <Label htmlFor="reason">Grund</Label>
        <Textarea id="reason" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={300} />
        <DialogFooter>
          <Button variant="ghost" onClick={onCancel}>Abbrechen</Button>
          <Button disabled={!reason.trim()} onClick={() => { onConfirm(reason.trim()); setReason(''); }}>Zurückschieben</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
