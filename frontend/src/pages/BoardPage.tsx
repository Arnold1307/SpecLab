import { useState } from 'react';
import { DndContext, KeyboardSensor, PointerSensor, useDroppable, useSensor, useSensors, type DragEndEvent } from '@dnd-kit/core';
import { toast } from 'sonner';
import { useBoard, useMoveCard } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import type { Stage } from '@/api/types';
import { usePersona } from '@/app/personaContext';
import { BoardCard } from '@/features/board/BoardCard';
import { ReasonDialog } from '@/features/board/ReasonDialog';
import { planMove } from '@/features/board/planMove';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorNote } from '@/shared/ErrorNote';

function Column({ stage, label, jiraStatus, children }: { stage: string; label: string; jiraStatus: string; children: React.ReactNode }) {
  const { setNodeRef, isOver } = useDroppable({ id: stage });
  return (
    <section
      ref={setNodeRef}
      aria-label={`${label} (JIRA: ${jiraStatus})`}
      className={`flex min-w-52 flex-1 flex-col gap-2 rounded-xl p-2 ${isOver ? 'bg-secondary' : 'bg-muted'}`}
    >
      <header className="px-1">
        <h2 className="font-semibold">{label}</h2>
        <p className="text-xs text-muted-foreground">JIRA: {jiraStatus}</p>
      </header>
      {children}
    </section>
  );
}

export default function BoardPage() {
  const [filter, setFilter] = useState('ALL');
  const { data, error, refetch } = useBoard(filter);
  const move = useMoveCard();
  const { persona } = usePersona();
  const readOnly = persona?.role === 'PO';
  const [pending, setPending] = useState<{ key: string; to: Stage } | null>(null);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 5 } }), useSensor(KeyboardSensor));

  async function doMove(key: string, to: Stage, reason?: string) {
    try {
      await move.mutateAsync({ key, stage: to, reason });
      toast.success(`${key} verschoben`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  function onDragEnd(e: DragEndEvent) {
    if (!e.over) return;
    const from = e.active.data.current?.stage as Stage;
    const to = e.over.id as Stage;
    const dir = planMove(from, to);
    if (dir === 'none') return;
    if (dir === 'backward') setPending({ key: String(e.active.id), to });
    else doMove(String(e.active.id), to);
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
      {readOnly && <p className="rounded-lg bg-muted p-2 text-sm">Als PO siehst du das Board nur lesend.</p>}
      <p className="sr-only">Karten lassen sich mit der Leertaste aufnehmen, mit den Pfeiltasten verschieben und mit der Leertaste ablegen.</p>
      <DndContext
        sensors={sensors}
        onDragEnd={onDragEnd}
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
            <Column key={c.stage} stage={c.stage} label={c.label} jiraStatus={c.jiraStatus}>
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
          if (pending) doMove(pending.key, pending.to, reason);
          setPending(null);
        }}
      />
    </div>
  );
}
