import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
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
import { filterCards, sortCards, type CardSort } from '@/features/board/filterCards';
import { ColumnNamesForm } from '@/features/board/ColumnNamesForm';
import { useStageLabels } from '@/api/stageLabelApi';
import { Input } from '@/components/ui/input';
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
  // Suche und Ansicht stehen in der URL, damit ein gefilterter Blick teilbar und nach Reload erhalten bleibt.
  const [params, setParams] = useSearchParams();
  const query = params.get('q') ?? '';
  const listView = params.get('ansicht') === 'liste';
  const sort: CardSort | null = params.get('sortierung') === 'titel' ? 'titel' : params.get('sortierung') === 'schluessel' ? 'schluessel' : null;
  const searchRef = useRef<HTMLInputElement>(null);
  // "/" springt ins Suchfeld, wenn gerade kein Feld Text erhält (wie in Linear).
  useEffect(() => {
    function onSlash(e: KeyboardEvent) {
      if (e.key !== '/' || e.ctrlKey || e.metaKey || e.altKey) return;
      const t = e.target;
      if (t instanceof HTMLElement && (t.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(t.tagName))) return;
      e.preventDefault();
      searchRef.current?.focus();
    }
    window.addEventListener('keydown', onSlash);
    return () => window.removeEventListener('keydown', onSlash);
  }, []);
  function updateParams(next: { q?: string; liste?: boolean; sortierung?: CardSort | null }) {
    const copy = new URLSearchParams(params);
    if (next.q !== undefined) {
      if (next.q) copy.set('q', next.q);
      else copy.delete('q');
    }
    if (next.liste !== undefined) {
      if (next.liste) copy.set('ansicht', 'liste');
      else copy.delete('ansicht');
    }
    if (next.sortierung !== undefined) {
      if (next.sortierung) copy.set('sortierung', next.sortierung);
      else copy.delete('sortierung');
    }
    setParams(copy, { replace: true });
  }
  const projectId = useActiveProjectId();
  const activeProjectName = useProjectOptional()?.activeProject?.name;
  const { data, error, refetch } = useBoard(filter, projectId);
  const move = useMoveCard();
  // Schreibrecht kommt aus den Projektrollen im aktiven Projekt, nicht aus der globalen Rolle.
  const mayMove = canMoveCards(useActiveProjectRoles());
  const readOnly = !mayMove;
  const roles = useActiveProjectRoles();
  // Spaltennamen ändern: PO, RE oder Projektadmin.
  const mayRename = roles.some((r) => ['PO', 'RE', 'PROJECT_ADMIN'].includes(r));
  const [naming, setNaming] = useState(false);
  const labels = useStageLabels(projectId);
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
  const columns = data.columns.map((c) => ({ ...c, visibleCards: filterCards(c.cards, query) }));
  const visibleTotal = columns.reduce((sum, c) => sum + c.visibleCards.length, 0);
  const totalCards = data.columns.reduce((sum, c) => sum + c.cards.length, 0);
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
        <div className="ml-auto flex flex-wrap items-center gap-2">
          {mayRename && projectId && (
            <Button size="sm" variant="outline" aria-pressed={naming} onClick={() => setNaming((v) => !v)}>
              Spalten benennen
            </Button>
          )}
          <Input
            ref={searchRef}
            type="search"
            aria-label="Tickets filtern"
            placeholder="Filtern: Schlüssel, Titel, Phase…"
            value={query}
            onChange={(e) => updateParams({ q: e.target.value })}
            className="h-8 w-64"
            data-testid="board-search"
          />
          {listView && (
            <select
              aria-label="Sortierung"
              className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm"
              value={sort ?? 'phase'}
              onChange={(e) => updateParams({ sortierung: e.target.value === 'phase' ? null : (e.target.value as CardSort) })}
            >
              <option value="phase">Nach Phase</option>
              <option value="schluessel">Nach Schlüssel</option>
              <option value="titel">Nach Titel</option>
            </select>
          )}
          <Button size="sm" variant={listView ? 'outline' : 'default'} aria-pressed={!listView} onClick={() => updateParams({ liste: false })}>
            Board
          </Button>
          <Button size="sm" variant={listView ? 'default' : 'outline'} aria-pressed={listView} onClick={() => updateParams({ liste: true })}>
            Liste
          </Button>
        </div>
      </div>
      {query.trim() && (
        <p className="text-sm text-muted-foreground" role="status">
          {visibleTotal} von {totalCards} Tickets passen zu „{query.trim()}“.{' '}
          <button type="button" className="underline" onClick={() => updateParams({ q: '' })}>
            Filter löschen
          </button>
        </p>
      )}
      {naming && projectId && labels.data && (
        <ColumnNamesForm projectId={projectId} columns={labels.data} onDone={() => setNaming(false)} />
      )}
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
      {listView ? (
        <div className="space-y-4" data-testid="board-list">
          {columns.map((c) => (
            <section key={c.stage} aria-label={`${c.label} (Liste)`} className="rounded-xl border border-border bg-card">
              <h2 className="flex items-center justify-between border-b border-border px-4 py-2 font-semibold">
                {c.label}
                <span className="text-xs font-normal text-muted-foreground">{c.visibleCards.length}</span>
              </h2>
              {c.visibleCards.length === 0 ? (
                <p className="px-4 py-3 text-sm text-muted-foreground">Keine Tickets in dieser Phase.</p>
              ) : (
                <ul className="divide-y divide-border">
                  {(sort ? sortCards(c.visibleCards, sort) : c.visibleCards).map((card) => (
                    <li key={card.key} className="flex items-center gap-3 px-4 py-2 text-sm">
                      <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{card.key}</span>
                      <Link to={`/items/${card.key}`} className="flex-1 font-medium hover:underline">
                        {card.title}
                      </Link>
                      <span className="hidden text-xs text-muted-foreground md:inline">{card.stageHint}</span>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          ))}
        </div>
      ) : (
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
          {columns.map((c) => (
            <Column key={c.stage} stage={c.stage} label={c.label} jiraStatus={c.jiraStatus} hint={readOnly ? null : hintFor(c.stage)}>
              {c.visibleCards.map((card) => (
                <BoardCard key={card.key} card={card} stage={c.stage} draggable={!readOnly} />
              ))}
            </Column>
          ))}
        </div>
      </DndContext>
      )}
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
