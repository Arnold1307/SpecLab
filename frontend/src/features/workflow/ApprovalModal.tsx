import { errorMessage } from '@/api/problem';
import { useState } from 'react';
import { Check, XCircle, MinusCircle, AlertCircle } from 'lucide-react';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { useRecordApproval } from '@/api/workflowHooks';

export type ApprovalModalProps = {
  open: boolean;
  featureId: string;
  featureTitle?: string;
  currentStageName?: string;
  specSummary?: string;
  onClose: () => void;
  onSuccess?: () => void;
};

export function ApprovalModal({
  open,
  featureId,
  featureTitle,
  currentStageName,
  specSummary,
  onClose,
  onSuccess,
}: ApprovalModalProps) {
  const [comment, setComment] = useState('');
  const [selectedDecision, setSelectedDecision] = useState<'APPROVED' | 'REJECTED' | 'ABSTAIN'>('APPROVED');
  const [validationError, setValidationError] = useState<string | null>(null);

  const approvalMutation = useRecordApproval();

  const handleDecision = (decision: 'APPROVED' | 'REJECTED' | 'ABSTAIN') => {
    setSelectedDecision(decision);
    setValidationError(null);
  };

  const handleSubmit = async () => {
    if (selectedDecision === 'REJECTED' && !comment.trim()) {
      setValidationError('Bitte gib eine Begründung für die Nachbesserung an.');
      return;
    }

    try {
      await approvalMutation.mutateAsync({
        featureId,
        payload: {
          decision: selectedDecision,
          comment: comment.trim() || undefined,
        },
      });
      setComment('');
      setValidationError(null);
      if (onSuccess) onSuccess();
      onClose();
    } catch (err) {
      setValidationError(errorMessage(err) || 'Fehler beim Übermitteln der Entscheidung.');
    }
  };

  return (
    <Dialog open={open} onOpenChange={(isOpen) => !isOpen && onClose()}>
      <DialogContent data-testid="approval-modal" className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Freigabe entscheiden: {featureTitle || featureId}</DialogTitle>
          <DialogDescription>
            {featureId} {currentStageName ? `· Phase: ${currentStageName}` : ''}
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4 py-2 text-sm">
          {specSummary && (
            <div className="rounded-lg border border-border bg-muted/30 p-3 text-xs text-muted-foreground max-h-32 overflow-y-auto">
              <span className="font-semibold text-foreground block mb-1">Zusammenfassung:</span>
              {specSummary}
            </div>
          )}

          {/* Decision selection pills */}
          <div className="space-y-2">
            <Label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Deine Entscheidung
            </Label>
            <div className="grid grid-cols-3 gap-2">
              <button
                type="button"
                onClick={() => handleDecision('APPROVED')}
                className={`flex flex-col items-center justify-center gap-1 rounded-lg border p-3 text-xs font-medium transition-all ${
                  selectedDecision === 'APPROVED'
                    ? 'border-success bg-success/15 text-success ring-2 ring-success/40'
                    : 'border-border bg-card text-muted-foreground hover:bg-muted'
                }`}
              >
                <Check className="size-4" aria-hidden />
                <span>Freigeben</span>
              </button>

              <button
                type="button"
                onClick={() => handleDecision('REJECTED')}
                className={`flex flex-col items-center justify-center gap-1 rounded-lg border p-3 text-xs font-medium transition-all ${
                  selectedDecision === 'REJECTED'
                    ? 'border-destructive bg-destructive/15 text-destructive ring-2 ring-destructive/40'
                    : 'border-border bg-card text-muted-foreground hover:bg-muted'
                }`}
              >
                <XCircle className="size-4" aria-hidden />
                <span>Nachbessern</span>
              </button>

              <button
                type="button"
                onClick={() => handleDecision('ABSTAIN')}
                className={`flex flex-col items-center justify-center gap-1 rounded-lg border p-3 text-xs font-medium transition-all ${
                  selectedDecision === 'ABSTAIN'
                    ? 'border-foreground/30 bg-muted text-foreground ring-2 ring-foreground/20'
                    : 'border-border bg-card text-muted-foreground hover:bg-muted'
                }`}
              >
                <MinusCircle className="size-4" aria-hidden />
                <span>Enthalten</span>
              </button>
            </div>
          </div>

          {/* Comment / Reason textarea */}
          <div className="space-y-1.5">
            <Label htmlFor="approval-comment">
              Kommentar {selectedDecision === 'REJECTED' ? '(Erforderlich)' : '(Optional)'}
            </Label>
            <Textarea
              id="approval-comment"
              placeholder={
                selectedDecision === 'REJECTED'
                  ? 'Welche Punkte müssen nachgebessert werden?'
                  : 'Hinweise, Feedback oder Anmerkungen...'
              }
              value={comment}
              onChange={(e) => {
                setComment(e.target.value);
                if (validationError) setValidationError(null);
              }}
              rows={3}
            />
          </div>

          {/* Error notice */}
          {validationError && (
            <div className="flex items-center gap-2 rounded-lg border border-destructive/40 bg-destructive/10 p-2.5 text-xs text-destructive">
              <AlertCircle className="size-4 shrink-0" aria-hidden />
              <span>{validationError}</span>
            </div>
          )}
        </div>

        <DialogFooter className="gap-2 sm:gap-0">
          <Button type="button" variant="ghost" onClick={onClose} disabled={approvalMutation.isPending}>
            Abbrechen
          </Button>
          <Button
            type="button"
            variant={selectedDecision === 'REJECTED' ? 'destructive' : 'default'}
            onClick={handleSubmit}
            disabled={approvalMutation.isPending}
          >
            {approvalMutation.isPending ? 'Speichere...' : 'Entscheidung übermitteln'}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
