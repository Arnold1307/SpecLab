import { useState } from 'react';
import { Check, Circle } from 'lucide-react';
import type { ReviewView } from '@/api/types';
import type { Persona } from '@/app/PersonaProvider';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

const ROLES = [
  ['RE', 'RE'],
  ['DEV', 'Dev'],
] as const;

export function ApprovalCard({
  review,
  persona,
  busy,
  onDecide,
}: {
  review: ReviewView;
  persona?: Persona;
  busy: boolean;
  onDecide: (v: { verdict: 'APPROVED' | 'CHANGES_REQUESTED'; comment?: string }) => void;
}) {
  const [asking, setAsking] = useState(false);
  const [comment, setComment] = useState('');
  const canVote =
    !!persona &&
    (persona.role === 'RE' || persona.role === 'DEV') &&
    review.specStatus === 'IN_REVIEW' &&
    !review.approvals?.some((a) => a.personaId === persona.id);

  return (
    <section aria-label="Freigabe" className="space-y-3 rounded-xl border border-border bg-card p-4">
      <h2 className="font-semibold">Freigabe</h2>
      <ul className="space-y-1 text-sm">
        {ROLES.map(([role, label]) => {
          const a = review.approvals?.find((x) => x.role === role);
          return (
            <li key={role} className="flex items-center gap-2">
              {a?.verdict === 'APPROVED' ? (
                <Check className="size-4 text-success" aria-hidden />
              ) : (
                <Circle className="size-4 text-muted-foreground" aria-hidden />
              )}
              {a
                ? `${label}: ${a.personaName} hat ${a.verdict === 'APPROVED' ? 'freigegeben' : 'Änderungen angefordert'}`
                : `${label}: ausstehend`}
            </li>
          );
        })}
      </ul>
      {review.specStatus === 'APPROVED' && (
        <p role="status" className="rounded-lg bg-hint-bg p-3 text-sm text-hint">
          Freigegeben. Die Karte ist jetzt in „Umsetzung“, JIRA steht auf „In Progress“.
        </p>
      )}
      {persona && persona.role !== 'RE' && persona.role !== 'DEV' && review.specStatus === 'IN_REVIEW' && (
        <p className="text-sm text-muted-foreground">Freigeben können RE und Dev.</p>
      )}
      {canVote && !asking && (
        <div className="flex gap-2">
          <Button disabled={busy} onClick={() => onDecide({ verdict: 'APPROVED' })}>
            Freigeben
          </Button>
          <Button variant="outline" disabled={busy} onClick={() => setAsking(true)}>
            Änderungen anfordern
          </Button>
        </div>
      )}
      {canVote && asking && (
        <div className="space-y-2">
          <Label htmlFor="changes">Was soll geändert werden?</Label>
          <Textarea id="changes" value={comment} onChange={(e) => setComment(e.target.value)} maxLength={2000} />
          <div className="flex gap-2">
            <Button
              disabled={busy || !comment.trim()}
              onClick={() => onDecide({ verdict: 'CHANGES_REQUESTED', comment: comment.trim() })}
            >
              Änderungen anfordern senden
            </Button>
            <Button variant="ghost" onClick={() => setAsking(false)}>
              Abbrechen
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
