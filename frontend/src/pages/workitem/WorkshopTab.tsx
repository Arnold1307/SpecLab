import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { useChangeStep, useEditDecision, useSession, useStartWorkshop } from '@/api/hooks';
import { useEventStream } from '@/api/useEventStream';
import type { Step } from '@/api/types';
import { Button } from '@/components/ui/button';
import { ErrorNote } from '@/shared/ErrorNote';
import { InfoTip } from '@/shared/InfoTip';
import { StepPath } from '@/features/workshop/StepPath';
import { Conversation } from '@/features/workshop/Conversation';
import { AnswerBox } from '@/features/workshop/AnswerBox';
import { workshopStreamUrl } from '@/features/workshop/streamUrl';
import { LiveSpecPanel } from '@/features/workshop/LiveSpecPanel';
import { useItemContext } from './WorkItemLayout';

const MORE = 'Bitte stelle mir noch eine weitere Frage.';

export default function WorkshopTab() {
  const { item } = useItemContext();
  const navigate = useNavigate();
  const start = useStartWorkshop();
  useEffect(() => {
    start.mutate(item.key); /* einmal pro Feature */
  }, [item.key]); // eslint-disable-line react-hooks/exhaustive-deps
  const sessionId = start.data?.id;
  const { data: session, refetch } = useSession(sessionId);
  const stream = useEventStream<unknown>();
  const changeStep = useChangeStep(sessionId ?? '');
  const editDecision = useEditDecision(sessionId ?? '');
  const autoStarted = useRef<string | null>(null);
  const [withDocs, setWithDocs] = useState(false);

  const editable = item.stage === 'DRAFT';
  const step = (session?.step ?? 'UNDERSTAND') as Step;
  const asking = step === 'UNDERSTAND' || step === 'CHALLENGE';

  // Erste Frage bzw. erste Frage nach Schrittwechsel automatisch holen
  useEffect(() => {
    const next = async () => {
      if (!sessionId) return;
      try {
        await stream.run(workshopStreamUrl(sessionId, 'next', withDocs));
      } finally {
        refetch();
      }
    };

    if (!session || !editable || !asking || session.pendingQuestionId || stream.running) return;
    const marker = `${session.id}-${session.step}-${session.messages?.length ?? 0}`;
    if (autoStarted.current === marker) return;
    autoStarted.current = marker;
    next();
  }, [session, editable, asking, stream.running, sessionId, refetch, stream, withDocs]);

  async function next() {
    if (!sessionId) return;
    try {
      await stream.run(workshopStreamUrl(sessionId, 'next', withDocs));
    } finally {
      refetch();
    }
  }

  async function answer(text: string) {
    if (!sessionId || !session?.pendingQuestionId) return;
    try {
      await stream.run(workshopStreamUrl(sessionId, 'answers', withDocs), { questionId: session.pendingQuestionId, text });
    } finally {
      refetch();
    }
  }

  async function goTo(target: Step) {
    await changeStep.mutateAsync(target);
    if (target === 'GENERATE') {
      await stream.run(`/api/work-items/${item.key}/spec`);
      await changeStep.mutateAsync('HANDOVER');
      navigate(`/items/${item.key}/spec`);
    }
    refetch();
  }

  if (!session) return <p role="status">Werkstatt wird geöffnet …</p>;
  const pending = session.messages?.find((m) => m.id === session.pendingQuestionId);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <StepPath step={step} />
        {step === 'CHALLENGE' && (
          <span className="flex items-center gap-1 text-sm text-muted-foreground">
            Geprüft: {session.areasDone?.length ?? 0} von 6 Bereichen
            <InfoTip label="Auf Herz & Nieren prüfen">
              Die KI prüft Randfälle, Fehlerpfade, Nebenläufigkeit, Sicherheit &amp; Datenschutz, Performance und
              Widersprüche zum Code.
            </InfoTip>
          </span>
        )}
      </div>
      {!editable && (
        <p className="rounded-lg bg-muted p-3 text-sm">
          Die Werkstatt ist abgeschlossen – die Spec liegt zur Freigabe vor oder wird umgesetzt.
        </p>
      )}

      <div className="grid gap-4 lg:grid-cols-[1.2fr_1fr]">
        <section aria-label="Dialog mit dem KI-Sparringpartner" className="space-y-4">
          <Conversation messages={session.messages ?? []} pendingId={session.pendingQuestionId} />
          <p role="status" aria-live="polite" className="min-h-5 text-sm text-muted-foreground">
            {stream.status ?? ''}
          </p>
          <ErrorNote error={stream.error} onRetry={next} />
          {editable && asking && pending && (
            <AnswerBox
              choices={pending.choices ?? []}
              disabled={stream.running}
              recommendation={pending.recommendedAnswer}
              onAnswer={answer}
            />
          )}
          {editable && (
            <div className="flex flex-wrap items-center gap-2 border-t border-border pt-3">
              {session.readyForNextStep && (
                <span className="text-sm text-primary">Die KI empfiehlt: weiter zum nächsten Schritt.</span>
              )}
              {asking && (
                <Button variant="outline" disabled={stream.running || !pending} onClick={() => answer(MORE)}>
                  Weitere Frage
                </Button>
              )}
              {asking && (
                <Button
                  variant={withDocs ? 'default' : 'outline'}
                  aria-pressed={withDocs}
                  disabled={stream.running}
                  onClick={() => setWithDocs((v) => !v)}
                >
                  Mit Doku (grill-with-docs)
                </Button>
              )}
              {step === 'UNDERSTAND' && (
                <Button disabled={stream.running} onClick={() => goTo('CHALLENGE')}>
                  Weiter zu Schritt ②
                </Button>
              )}
              {step === 'CHALLENGE' && (
                <Button disabled={stream.running} onClick={() => goTo('GENERATE')}>
                  Weiter zu Schritt ③: Spec erzeugen
                </Button>
              )}
              {(step === 'GENERATE' || step === 'HANDOVER') && (
                <>
                  <Button nativeButton={false} render={<Link to={`/items/${item.key}/spec`} />}>
                    Spec ansehen
                  </Button>
                  <Button variant="outline" onClick={() => goTo('CHALLENGE')}>
                    Zurück zu Schritt ②
                  </Button>
                </>
              )}
            </div>
          )}
        </section>
        <LiveSpecPanel
          goal={item.title}
          decisions={session.decisions ?? []}
          editable={editable}
          onEdit={(decisionId, text) => editDecision.mutateAsync({ decisionId, text })}
        />
      </div>
    </div>
  );
}
