import { useState } from 'react';
import {
  DndContext,
  KeyboardSensor,
  PointerSensor,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
  type DragStartEvent,
} from '@dnd-kit/core';
import { toast } from 'sonner';
import { useBoard, useMoveCard } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import type { Stage } from '@/api/types';
import { useActiveProjectId, useActiveProjectRoles, useProjectOptional } from '@/app/projectContext';
import { BoardCard } from '@/features/board/BoardCard';
import { ReasonDialog } from '@/features/board/ReasonDialog';
import { canMoveCards, moveRule, type MoveRule } from '@/features/board/planMove';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorNote } from '@/shared/ErrorNote';

type DropHint = { allowed: true } | { allowed: false; reason: string };

function Column({
  stage,
  label,
  jiraStatus,
  hint,
  children,
}: {
  stage: string;
  label: string;
  jiraStatus: string;
  /** Zieh-Hinweis für diese Spalte; null, solange nichts gezogen wird. */
  hint: DropHint | null;
  children: React.ReactNode;
}) {
  const { setNodeRef, isOver } = useDroppable({ id: stage });
  const reason = hint && 'reason' in hint ? hint.reason : null;
  const invalid = reason !== null;
  const valid = hint !== null && !invalid;
  return (
    <section
      ref={setNodeRef}
      aria-label={`${label} (JIRA: ${jiraStatus})`}
      data-drop={hint ? (hint.allowed ? 'valid' : 'invalid') : undefined}
      className={`flex min-w-52 flex-1 flex-col gap-2 rounded-xl border-2 p-2 transition-colors ${
        isOver && valid
          ? 'border-primary bg-secondary'
          : isOver && invalid
            ? 'border-danger/60 bg-danger/5'
            : valid
              ? 'border-dashed border-primary/50 bg-muted'
              : 'border-transparent bg-muted'
      } ${invalid && !isOver ? 'opacity-50' : ''}`}
    >
      <header className="px-1">
        <h2 className="font-semibold">{label}</h2>
        <p className="text-xs text-muted-foreground">JIRA: {jiraStatus}</p>
        {isOver && reason && (
          <p role="status" className="mt-1 text-xs font-medium text-danger">
            {reason}
          </p>
        )}
      </header>
      {children}
    </section>
  );
}

export default function BoardPage() {
  const [filter, setFilter] = useState('ALL');
  const projectId = useActiveProjectId();
  const activeProjectName = useProjectOptional()?.activeProject?.name;
  const { data, error, refetch } = useBoard(filter, projectId);
  const move = useMoveCard();
  // Schreibrecht kommt aus den Projektrollen im aktiven Projekt, nicht aus der globalen Rolle.
  const mayMove = canMoveCards(useActiveProjectRoles());
  const readOnly = !mayMove;
  const [pending, setPending] = useState<{ key: string; to: Stage } | null>(null);
  const [dragging, setDragging] = useState<{ key: string; from: Stage } | null>(null);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 5 } }), useSensor(KeyboardSensor));

  async function doMove(key: string, to: Stage, reason?: string) {
    try {
      await move.mutateAsync({ key, stage: to, reason });
      toast.success(`${key} verschoben`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  function hintFor(stage: string): DropHint | null {
    if (!dragging) return null;
    const rule: MoveRule = moveRule(dragging.from, stage as Stage, mayMove);
    return 'reason' in rule ? { allowed: false, reason: rule.reason } : { allowed: true };
  }

  function onDragStart(e: DragStartEvent) {
    setDragging({ key: String(e.active.id), from: e.active.data.current?.stage as Stage });
  }

  function onDragEnd(e: DragEndEvent) {
    setDragging(null);
    if (!e.over) return;
    const from = e.active.data.current?.stage as Stage;
    const to = e.over.id as Stage;
    const rule = moveRule(from, to, mayMove);
    if ('reason' in rule) {
      toast.error(rule.reason);
      return;
    }
    if (rule.direction === 'none') return;
    if (rule.needsReason) setPending({ key: String(e.active.id), to });
    else void doMove(String(e.active.id), to);
  }

  if (error) return <ErrorNote error={error} onRetry={() => void refetch()} />;
  if (!data) return <Skeleton className="h-40 w-full" />;
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <h1 className="mr-4 text-2xl font-semibold">Board</h1>
        {[
          ['ALL', `Alle ${data.counts.all}`],
          ['FEATURES', `Features ${data.counts.features}`],
          ['INCIDENTS', `Incidents ${data.counts.incidents}`],
        ].map(([v, l]) => (
          <Button
            key={v}
            size="sm"
            variant={filter === v ? 'default' : 'outline'}
            aria-pressed={filter === v}
            onClick={() => setFilter(v)}
          >
            {l}
          </Button>
        ))}
      </div>
      {readOnly && <p className="rounded-lg bg-muted p-2 text-sm">In diesem Projekt siehst du das Board nur lesend (deine Rolle hier darf keine Karten verschieben).</p>}
      {!readOnly && !dragging && (
        <p className="text-sm text-muted-foreground">
          Karten einfach ziehen. Nur zulässige Spalten werden hervorgehoben; Schritte zurück brauchen einen Grund.
        </p>
      )}
      <p className="sr-only">Karten lassen sich mit der Leertaste aufnehmen, mit den Pfeiltasten verschieben und mit der Leertaste ablegen.</p>
      {data.counts.all === 0 && (
        <div className="rounded-lg border border-dashed border-border bg-card p-4 text-sm">
          <p className="font-medium">Noch keine Tickets in {activeProjectName ?? 'diesem Projekt'}.</p>
          <p className="mt-1 text-muted-foreground">
            Lege mit „Neu anlegen“ das erste Feature an. Es erscheint dann in der Phase „Entwurf“.
          </p>
        </div>
      )}
      <DndContext
        sensors={sensors}
        onDragStart={onDragStart}
        onDragEnd={onDragEnd}
        onDragCancel={() => setDragging(null)}
        accessibility={{
          announcements: {
            onDragStart: ({ active }) => `${active.id} aufgenommen.`,
            onDragOver: ({ active, over }) => (over ? `${active.id} über Spalte ${over.id}.` : `${active.id} über keiner Spalte.`),
            onDragEnd: ({ active, over }) => (over ? `${active.id} in ${over.id} abgelegt.` : `${active.id} zurückgelegt.`),
            onDragCancel: ({ active }) => `Verschieben von ${active.id} abgebrochen.`,
          },
        }}
      >
        <div className="flex gap-3 overflow-x-auto pb-2">
          {data.columns.map((c) => (
            <Column key={c.stage} stage={c.stage} label={c.label} jiraStatus={c.jiraStatus} hint={readOnly ? null : hintFor(c.stage)}>
              {c.cards.map((card) => (
                <BoardCard key={card.key} card={card} stage={c.stage} draggable={!readOnly} />
              ))}
            </Column>
          ))}
        </div>
      </DndContext>
      <ReasonDialog
        open={!!pending}
        onCancel={() => setPending(null)}
        onConfirm={(reason) => {
          if (pending) void doMove(pending.key, pending.to, reason);
          setPending(null);
        }}
      />
    </div>
  );
}
