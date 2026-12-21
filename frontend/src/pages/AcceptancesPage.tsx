import { ErrorNote } from '@/shared/ErrorNote';
import { useActiveProjectId } from '@/app/projectContext';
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
import { usePersona } from '@/app/personaContext';
import { AcceptanceCard } from '@/features/acceptance/AcceptanceCard';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { EmptyState } from '@/shared/EmptyState';

const ACCEPTANCE_STAGES = [
  'STAGING',
  'DEV_TEST',
  'DEMO_DONE',
  'IN_ACCEPTANCE',
  'ACCEPTED',
  'APPROVED',
  'PRODUCTION',
];

function FeatureAcceptanceDetail({
  itemKey,
  title,
  stage,
}: {
  itemKey: string;
  title: string;
  stage: string;
}) {
  const { persona } = usePersona();
  const { data: spec, isLoading: isSpecLoading, isError: isSpecError, error: specError } = useSpec(itemKey);
  const { data: acceptances = [], isLoading: isAcceptancesLoading } = useAcceptances(spec?.id);
  const recordAcceptance = useRecordAcceptance(spec?.id ?? '');
  const requestRetest = useRequestRetest(spec?.id ?? '');
  const [comment, setComment] = useState('');
  const [retestReason, setRetestReason] = useState('');

  const canAct = Boolean(spec?.id) && (persona?.role === 'QA' || persona?.role === 'RE');

  async function onAccept() {
    if (!spec?.id || !persona) return;
    try {
      await recordAcceptance.mutateAsync({
        role: persona.role,
        comment: comment.trim() || 'Abnahme erfolgreich',
      });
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
        {isSpecLoading ? (
          <p role="status" className="text-sm text-muted-foreground">Lade Spec-Daten …</p>
        ) : isSpecError || !spec ? (
          <EmptyState
            title="Keine Spec vorhanden"
            text={specError ? (specError as ApiError).message : `Für ${itemKey} existiert noch keine Spec-Version.`}
          />
        ) : (
          <>
            {isAcceptancesLoading ? (
              <p role="status" className="text-sm text-muted-foreground">Lade Abnahmen …</p>
            ) : acceptances.length === 0 ? (
              <EmptyState
                title="Keine Abnahmen"
                text="Noch keine Abnahme-Entscheidungen für diese Spec-Version protokolliert."
              />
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
          </>
        )}
      </CardContent>
    </Card>
  );
}

export default function AcceptancesPage() {
  const boardProjectId = useActiveProjectId();
  const { data: board, isLoading: isBoardLoading, isError: isBoardError, error: boardError, refetch: refetchBoard } = useBoard('ALL', boardProjectId);
  const { data: inbox = [] } = useInbox();
  const [selectedKey, setSelectedKey] = useState<string>('');

  const cards =
    board?.columns
      .filter((col) => ACCEPTANCE_STAGES.includes(col.stage))
      .flatMap((col) => col.cards.map((c) => ({ ...c, stage: col.stage }))) ?? [];

  const activeCard = cards.find((c) => c.key === selectedKey) ?? cards[0];
  const activeKey = activeCard?.key ?? '';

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

      {isBoardError && (
        <ErrorNote error={boardError as Error} onRetry={() => void refetchBoard()} />
      )}

      {isBoardLoading ? (
        <p role="status" className="text-sm text-muted-foreground">Lade Features …</p>
      ) : cards.length === 0 ? (
        <EmptyState
          title="Keine Features in Abnahme"
          text="Sobald ein Feature auf Staging bereitsteht, erscheint es hier zur Abnahme durch QA und RE."
        />
      ) : (
        <div className="grid gap-6 md:grid-cols-12">
          <section aria-label="Feature-Kandidaten" className="space-y-2 md:col-span-4">
            <h2 className="text-sm font-semibold text-muted-foreground">
              Kandidaten ({cards.length})
            </h2>
            <ul className="space-y-1.5" role="list">
              {cards.map((c) => {
                const isSelected = c.key === activeKey;
                return (
                  <li key={c.key}>
                    <button
                      type="button"
                      onClick={() => setSelectedKey(c.key)}
                      aria-pressed={isSelected}
                      aria-current={isSelected ? 'true' : undefined}
                      className={`w-full rounded-lg border p-3 text-left transition ${
                        isSelected
                          ? 'border-primary bg-primary/10 shadow-sm'
                          : 'border-border bg-card hover:border-primary/50'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-sm">{c.key}</span>
                        <span className="rounded-full bg-muted px-2 py-0.5 text-xs font-medium">
                          {c.stage}
                        </span>
                      </div>
                      <p className="mt-1 line-clamp-1 text-xs text-muted-foreground">{c.title}</p>
                    </button>
                  </li>
                );
              })}
            </ul>
          </section>

          <section aria-label="Abnahme-Details" className="md:col-span-8">
            {activeCard && (
              <FeatureAcceptanceDetail
                key={activeCard.key}
                itemKey={activeCard.key}
                title={activeCard.title}
                stage={activeCard.stage}
              />
            )}
          </section>
        </div>
      )}
    </div>
  );
}
