import { useState } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { CheckCircle2, RotateCcw } from 'lucide-react';
import {
  useAcceptances,
  useBoard,
  useInbox,
  useRecordAcceptance,
  useRequestRetest,
  useSpec,
} from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { usePersona } from '@/app/PersonaProvider';
import { AcceptanceCard } from '@/features/acceptance/AcceptanceCard';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { EmptyState } from '@/shared/EmptyState';

function FeatureAcceptancePanel({ itemKey, title, stage }: { itemKey: string; title: string; stage: string }) {
  const { persona } = usePersona();
  const { data: spec } = useSpec(itemKey);
  const { data: acceptances = [] } = useAcceptances(spec?.id);
  const recordAcceptance = useRecordAcceptance(spec?.id ?? '');
  const requestRetest = useRequestRetest(spec?.id ?? '');
  const [comment, setComment] = useState('');
  const [retestReason, setRetestReason] = useState('');

  const canAct = Boolean(spec?.id) && (persona?.role === 'QA' || persona?.role === 'RE');

  async function onAccept() {
    if (!spec?.id || !persona) return;
    try {
      await recordAcceptance.mutateAsync({ role: persona.role, comment: comment.trim() || 'Abnahme erfolgreich' });
      setComment('');
      toast.success(`Abnahme für ${itemKey} gespeichert.`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  async function onRetest() {
    if (!spec?.id || !persona) return;
    if (!retestReason.trim()) {
      toast.error('Bitte gib einen Grund für den Retest an.');
      return;
    }
    try {
      await requestRetest.mutateAsync({ role: persona.role, reason: retestReason.trim() });
      setRetestReason('');
      toast.success(`Retest für ${itemKey} angefordert.`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  return (
    <Card>
      <CardHeader className="pb-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <CardTitle className="text-lg">
            <Link to={`/items/${itemKey}`} className="hover:underline">
              {itemKey} · {title}
            </Link>
          </CardTitle>
          <span className="rounded-full bg-muted px-3 py-1 text-xs font-medium">{stage}</span>
        </div>
      </CardHeader>
      <CardContent className="space-y-4">
        {acceptances.length === 0 ? (
          <p className="text-sm text-muted-foreground">Noch keine Abnahmen protokolliert.</p>
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {acceptances.map((a) => (
              <AcceptanceCard
                key={a.id}
                acceptance={{
                  id: a.id,
                  specVersionId: a.specVersionId,
                  personaId: a.persona.name,
                  role: a.role,
                  status: a.status,
                  acceptedAt: a.acceptedAt,
                  retestReason: a.retestReason,
                  comment: a.comment,
                }}
              />
            ))}
          </div>
        )}

        {canAct && (
          <div className="grid gap-4 border-t border-border pt-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor={`comment-${itemKey}`}>Kommentar zur Abnahme ({persona?.role})</Label>
              <div className="flex gap-2">
                <Input
                  id={`comment-${itemKey}`}
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  placeholder="Optionaler Prüfkommentar …"
                />
                <Button onClick={onAccept} disabled={recordAcceptance.isPending}>
                  <CheckCircle2 className="mr-1.5 size-4" aria-hidden />
                  Abnehmen
                </Button>
              </div>
            </div>

            <div className="space-y-2">
              <Label htmlFor={`retest-${itemKey}`}>Retest anfordern</Label>
              <div className="flex gap-2">
                <Input
                  id={`retest-${itemKey}`}
                  value={retestReason}
                  onChange={(e) => setRetestReason(e.target.value)}
                  placeholder="Grund für Nachtest …"
                />
                <Button variant="outline" onClick={onRetest} disabled={requestRetest.isPending}>
                  <RotateCcw className="mr-1.5 size-4" aria-hidden />
                  Retest
                </Button>
              </div>
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}

export default function AcceptancesPage() {
  const { data: board } = useBoard('ALL');
  const { data: inbox = [] } = useInbox();

  const cards =
    board?.columns
      .filter((col) => ['STAGING', 'IN_ACCEPTANCE', 'ACCEPTED', 'DEMO_DONE', 'PRODUCTION'].includes(col.stage))
      .flatMap((col) => col.cards.map((c) => ({ ...c, stage: col.stage }))) ?? [];

  const acceptanceInbox = inbox.filter((i) => i.taskType === 'GATE_2_ACCEPTANCE');

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold">Abnahmen (Gate 2)</h1>
        <p className="text-sm text-muted-foreground">
          Fachliche (RE) und qualitative (QA) Abnahme auf der Staging-/Demo-Umgebung vor dem Live-Release.
        </p>
      </header>

      {acceptanceInbox.length > 0 && (
        <section aria-label="Offene Abnahmen für dich" className="rounded-xl border border-primary/30 bg-primary/5 p-4">
          <h2 className="text-sm font-semibold text-primary">Wartet auf deine Abnahme ({acceptanceInbox.length})</h2>
          <ul className="mt-2 space-y-1 text-sm">
            {acceptanceInbox.map((item) => (
              <li key={item.workItemId} className="flex items-center justify-between">
                <span>
                  <strong>{item.key}</strong> · {item.title}
                </span>
                <span className="text-xs text-muted-foreground">{item.actionLabel}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      {cards.length === 0 ? (
        <EmptyState
          title="Keine Features in Abnahme"
          text="Sobald ein Feature auf Staging bereitsteht, erscheint es hier zur Abnahme durch QA und RE."
        />
      ) : (
        <div className="space-y-4">
          {cards.map((c) => (
            <FeatureAcceptancePanel key={c.key} itemKey={c.key} title={c.title} stage={c.stage} />
          ))}
        </div>
      )}
    </div>
  );
}
