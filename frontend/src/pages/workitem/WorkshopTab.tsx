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
import { ModelSelector } from '@/features/ai/ModelSelector';
import { useModelSelectionPending } from '@/api/aiModels';
import { KnowledgeProposalAction } from '@/features/ai/KnowledgeProposalAction';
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
  const modelSaving = useModelSelectionPending();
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
      } catch {
        // The stream exposes the error next to the dialog.
      } finally {
        refetch();
      }
    };

    if (!session || !editable || !asking || session.pendingQuestionId || stream.running || modelSaving) return;
    const marker = `${session.id}-${session.step}-${session.messages?.length ?? 0}`;
    if (autoStarted.current === marker) return;
    autoStarted.current = marker;
    next();
  }, [session, editable, asking, stream.running, sessionId, refetch, stream, modelSaving, withDocs]);

  async function next() {
    if (!sessionId || modelSaving) return;
    try {
      await stream.run(workshopStreamUrl(sessionId, 'next', withDocs));
    } catch {
      // The stream exposes the error next to the dialog.
    } finally {
      refetch();
    }
  }

  async function answer(text: string) {
    if (!sessionId || !session?.pendingQuestionId || modelSaving) return;
    try {
      await stream.run(workshopStreamUrl(sessionId, 'answers', withDocs), { questionId: session.pendingQuestionId, text });
    } catch {
      // Refetch below preserves the saved answer and pending question state.
    } finally {
      refetch();
    }
  }

  async function goTo(target: Step) {
    if (modelSaving || changeStep.isPending || stream.running) return;
    try {
      await changeStep.mutateAsync(target);
      if (target === 'GENERATE') {
        await stream.run(`/api/work-items/${item.key}/spec`);
        await changeStep.mutateAsync('HANDOVER');
        navigate(`/items/${item.key}/spec`);
      }
    } catch {
      // Mutation and stream errors are rendered below.
    } finally {
      refetch();
    }
  }

  // Wie in einem Chat: bei neuen Nachrichten nach unten scrollen.
  const endRef = useRef<HTMLDivElement>(null);
  const messageCount = session?.messages?.length ?? 0;
  useEffect(() => {
    endRef.current?.scrollIntoView?.({ block: 'end', behavior: 'smooth' });
  }, [messageCount, session?.pendingQuestionId]);

  if (start.error) return <ErrorNote error={start.error as never} />;
  if (!session) return <p role="status">Werkstatt wird geöffnet …</p>;
  const pending = session.messages?.find((m) => m.id === session.pendingQuestionId);

  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-4 pb-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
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

      {editable && sessionId && (
        <KnowledgeProposalAction
          key={sessionId}
          projectId={item.projectId}
          endpoint={`/api/workshops/${sessionId}/grill-with-docs`}
          disabled={stream.running}
        />
      )}

      <section aria-label="Dialog mit dem KI-Sparringpartner" className="flex flex-col gap-6">
        {(session.messages?.length ?? 0) === 0 && !stream.running && (
          <p className="py-10 text-center text-muted-foreground">
            Der KI-Sparringpartner stellt gleich die erste Frage zu „{item.title}“.
          </p>
        )}
        <Conversation messages={session.messages ?? []} pendingId={session.pendingQuestionId} />
        <div ref={endRef} />
        <p role="status" aria-live="polite" className="min-h-5 text-sm text-muted-foreground">
          {stream.status ?? ''}
        </p>
        <ErrorNote error={stream.error} onRetry={next} />
        <ErrorNote error={changeStep.error as never} />
      </section>

      {editable && (
        <div className="sticky bottom-0 space-y-3 bg-background/95 pt-2 backdrop-blur">
          <div className="flex flex-wrap items-center gap-2">
              {session.readyForNextStep && (
                <span className="text-sm text-primary">Die KI empfiehlt: weiter zum nächsten Schritt.</span>
              )}
              {asking && (
                <Button variant="outline" size="sm" className="rounded-full" disabled={stream.running || !pending} onClick={() => answer(MORE)}>
                  Weitere Frage
                </Button>
              )}
              {asking && (
                <Button
                  variant={withDocs ? 'default' : 'outline'}
                  size="sm"
                  className="rounded-full"
                  aria-pressed={withDocs}
                  disabled={stream.running}
                  onClick={() => setWithDocs((v) => !v)}
                >
                  Mit Doku (grill-with-docs)
                </Button>
              )}
              {step === 'UNDERSTAND' && (
                <Button size="sm" className="rounded-full" disabled={stream.running} onClick={() => goTo('CHALLENGE')}>
                  /grill-me · Anforderungen prüfen
                </Button>
              )}
              {step === 'CHALLENGE' && (
                <Button size="sm" className="rounded-full" disabled={stream.running} onClick={() => goTo('GENERATE')}>
                  /to-spec · Spec erzeugen
                </Button>
              )}
              {(step === 'GENERATE' || step === 'HANDOVER') && (
                <>
                  <Button size="sm" className="rounded-full" nativeButton={false} render={<Link to={`/items/${item.key}/spec`} />}>
                    Spec ansehen
                  </Button>
                  <Button variant="outline" size="sm" className="rounded-full" onClick={() => goTo('CHALLENGE')}>
                    Zurück zu Schritt ②
                  </Button>
                </>
              )}
          </div>
          {asking && pending && (
            <AnswerBox
              key={pending.id}
              choices={pending.choices ?? []}
              disabled={stream.running || modelSaving || changeStep.isPending}
              recommendation={pending.recommendedAnswer}
              onAnswer={answer}
            />
          )}
        </div>
      )}

      <details className="rounded-xl border border-border bg-card p-4">
        <summary className="cursor-pointer text-sm font-semibold">Spec-Entwurf anzeigen</summary>
        <div className="mt-4">
          <LiveSpecPanel
            goal={item.title}
            decisions={session.decisions ?? []}
            editable={editable}
            onEdit={(decisionId, text) => editDecision.mutateAsync({ decisionId, text })}
          />
        </div>
      </details>

      <details className="text-sm text-muted-foreground">
        <summary className="cursor-pointer">KI-Modelle</summary>
        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <ModelSelector purpose="GRILL" disabled={stream.running} />
          <ModelSelector purpose="SPEC_GENERATE" disabled={stream.running} />
        </div>
      </details>
    </div>
  );
}
