import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { Inbox } from 'lucide-react';
import { useActiveProjectId } from '@/app/projectContext';
import { useTriage, useTriageMutations, type IntakePayload, type TriageCard } from '@/api/triageApi';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

const TYPES: IntakePayload['type'][] = ['Story', 'Task', 'Bug', 'Epic'];
const PRIORITIES: { value: IntakePayload['priority']; label: string }[] = [
  { value: 'HIGH', label: 'Hoch' },
  { value: 'MEDIUM', label: 'Mittel' },
  { value: 'LOW', label: 'Niedrig' },
];

function IntakeForm({ projectId }: { projectId?: string }) {
  const { intake } = useTriageMutations();
  const [title, setTitle] = useState('');
  const [type, setType] = useState<IntakePayload['type']>('Story');
  const [priority, setPriority] = useState<IntakePayload['priority']>('MEDIUM');
  const [description, setDescription] = useState('');

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!title.trim()) return;
    try {
      const created = await intake.mutateAsync({ title, type, priority, description, projectId });
      toast.success(`${created.key} liegt im Posteingang`);
      setTitle('');
      setDescription('');
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <form onSubmit={submit} className="grid gap-3 md:grid-cols-[2fr_1fr_1fr]" aria-label="Neues Ticket in den Posteingang">
      <div className="md:col-span-3">
        <Label htmlFor="triage-title">Titel</Label>
        <Input id="triage-title" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Was soll passieren?" />
      </div>
      <div>
        <Label htmlFor="triage-type">Typ</Label>
        <select id="triage-type" className="h-11 w-full rounded-lg border border-input bg-transparent px-2 text-sm" value={type} onChange={(e) => setType(e.target.value as IntakePayload['type'])}>
          {TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
        </select>
      </div>
      <div>
        <Label htmlFor="triage-priority">Priorität</Label>
        <select id="triage-priority" className="h-11 w-full rounded-lg border border-input bg-transparent px-2 text-sm" value={priority} onChange={(e) => setPriority(e.target.value as IntakePayload['priority'])}>
          {PRIORITIES.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
        </select>
      </div>
      <div className="md:col-span-3">
        <Label htmlFor="triage-description">Beschreibung</Label>
        <textarea id="triage-description" rows={3} className="w-full rounded-lg border border-input bg-transparent px-2.5 py-2 text-sm" value={description} onChange={(e) => setDescription(e.target.value)} />
      </div>
      <div className="md:col-span-3">
        <Button type="submit" disabled={!title.trim() || intake.isPending}>In den Posteingang legen</Button>
      </div>
    </form>
  );
}

type Mode = 'decline' | 'duplicate';

function ReasonForm({ card, mode, onClose }: { card: TriageCard; mode: Mode; onClose: () => void }) {
  const { decline, duplicate } = useTriageMutations();
  // Eigener Zustand pro Formular: beim Wechsel von Ablehnen zu Duplikat startet das Feld leer.
  const [text, setText] = useState('');
  const busy = decline.isPending || duplicate.isPending;

  async function run(action: () => Promise<unknown>, success: string) {
    try {
      await action();
      toast.success(success);
      onClose();
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <form
      className="flex flex-wrap items-end gap-2"
      onSubmit={(e) => {
        e.preventDefault();
        if (!text.trim()) return;
        if (mode === 'decline') {
          void run(() => decline.mutateAsync({ key: card.key, reason: text.trim() }), `${card.key} abgelehnt`);
        } else {
          void run(() => duplicate.mutateAsync({ key: card.key, ofKey: text.trim() }), `${card.key} als Duplikat markiert`);
        }
      }}
    >
      <div className="min-w-60 flex-1">
        <Label htmlFor={`triage-${mode}-${card.key}`}>{mode === 'decline' ? 'Grund der Ablehnung' : 'Schlüssel des Originals (z. B. PROJ-12)'}</Label>
        <Input
          id={`triage-${mode}-${card.key}`}
          value={text}
          autoFocus
          onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Escape') onClose();
          }}
        />
      </div>
      <Button type="submit" size="sm" disabled={!text.trim() || busy}>
        {mode === 'decline' ? 'Ablehnen bestätigen' : 'Duplikat bestätigen'}
      </Button>
    </form>
  );
}

function TriageRow({
  card,
  selected,
  mode,
  onToggleMode,
  onClose,
}: {
  card: TriageCard;
  selected: boolean;
  mode: Mode | null;
  onToggleMode: (mode: Mode) => void;
  onClose: () => void;
}) {
  const { accept, decline, duplicate } = useTriageMutations();
  const busy = accept.isPending || decline.isPending || duplicate.isPending;

  async function run(action: () => Promise<unknown>, success: string) {
    try {
      await action();
      toast.success(success);
      onClose();
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <li data-testid={`triage-card-${card.key}`} data-selected={selected || undefined}>
      <Card className={selected ? 'ring-2 ring-primary' : undefined}>
        <CardContent className="space-y-3 p-4">
          <div className="flex flex-wrap items-start gap-3">
            <div className="min-w-0 flex-1">
              <p className="font-mono text-xs text-muted-foreground">{card.key} · {card.category} · {card.priority}</p>
              <Link to={`/items/${card.key}`} className="font-medium hover:underline">{card.title}</Link>
              {card.description && <p className="mt-1 line-clamp-2 text-sm text-muted-foreground">{card.description}</p>}
            </div>
            <div className="flex flex-wrap gap-2">
              <Button size="sm" aria-label="Annehmen" onClick={() => void run(() => accept.mutateAsync(card.key), `${card.key} angenommen und ins Board übernommen`)} disabled={busy}>
                Annehmen <kbd aria-hidden className="ml-1 hidden text-[10px] opacity-70 md:inline">1</kbd>
              </Button>
              <Button size="sm" variant="outline" aria-label="Ablehnen" aria-pressed={mode === 'decline'} onClick={() => onToggleMode('decline')} disabled={busy}>
                Ablehnen <kbd aria-hidden className="ml-1 hidden text-[10px] opacity-70 md:inline">2</kbd>
              </Button>
              <Button size="sm" variant="outline" aria-label="Duplikat" aria-pressed={mode === 'duplicate'} onClick={() => onToggleMode('duplicate')} disabled={busy}>
                Duplikat <kbd aria-hidden className="ml-1 hidden text-[10px] opacity-70 md:inline">3</kbd>
              </Button>
            </div>
          </div>
          {mode && (
            <ReasonForm key={mode} card={card} mode={mode} onClose={onClose} />
          )}
        </CardContent>
      </Card>
    </li>
  );
}

/** Tastatur wie in Linear: J/K wählen, 1 annehmen, 2 ablehnen, 3 Duplikat, Escape schließt das Formular. */
function useTriageKeys(count: number, onSelect: (index: number) => void, selected: number, actions: {
  accept: () => void;
  mode: (m: Mode) => void;
  close: () => void;
}) {
  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      const t = e.target;
      if (t instanceof HTMLElement && (t.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(t.tagName))) {
        return;
      }
      if (e.key === 'j' || e.key === 'ArrowDown') onSelect(Math.min(selected + 1, count - 1));
      else if (e.key === 'k' || e.key === 'ArrowUp') onSelect(Math.max(selected - 1, 0));
      else if (e.key === '1') actions.accept();
      else if (e.key === '2') actions.mode('decline');
      else if (e.key === '3') actions.mode('duplicate');
      else if (e.key === 'Escape') actions.close();
      else return;
      e.preventDefault();
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [count, selected, onSelect, actions]);
}

export default function TriagePage() {
  const projectId = useActiveProjectId();
  const { data, error, isLoading, refetch } = useTriage(projectId);
  const { accept } = useTriageMutations();
  const [selected, setSelected] = useState(0);
  const [mode, setMode] = useState<{ key: string; mode: Mode } | null>(null);
  const cards = data ?? [];
  const current = cards[Math.min(selected, Math.max(cards.length - 1, 0))];

  const actions = useMemo(
    () => ({
      accept: () => {
        if (!current || mode) return;
        void accept.mutateAsync(current.key).then(
          () => toast.success(`${current.key} angenommen und ins Board übernommen`),
          (err: unknown) => toast.error((err as ApiError).message),
        );
      },
      mode: (m: Mode) => {
        if (!current) return;
        setMode((prev) => (prev?.key === current.key && prev.mode === m ? null : { key: current.key, mode: m }));
      },
      close: () => setMode(null),
    }),
    [current, mode, accept],
  );
  useTriageKeys(cards.length, setSelected, Math.min(selected, Math.max(cards.length - 1, 0)), actions);

  if (error) return <ErrorNote error={error as ApiError} onRetry={() => void refetch()} />;
  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-2xl font-semibold"><Inbox className="size-6" aria-hidden /> Posteingang</h1>
        <p className="text-sm text-muted-foreground">
          Neue Tickets landen hier, bevor sie ins Team-Board kommen. Annehmen übernimmt sie ins Board. Ablehnen oder
          Duplikat archiviert sie und hält den Grund in der Historie fest.
        </p>
        <p className="text-xs text-muted-foreground">
          Tastatur: <kbd className="rounded border px-1">J</kbd>/<kbd className="rounded border px-1">K</kbd> wählen ·
          <kbd className="rounded border px-1"> 1</kbd> annehmen · <kbd className="rounded border px-1">2</kbd> ablehnen ·
          <kbd className="rounded border px-1"> 3</kbd> Duplikat · <kbd className="rounded border px-1">Esc</kbd> schließen
        </p>
      </header>

      <Card>
        <CardContent className="p-4">
          <IntakeForm projectId={projectId} />
        </CardContent>
      </Card>

      <section aria-labelledby="triage-open">
        <h2 id="triage-open" className="mb-2 text-lg font-semibold">
          Offen {isLoading ? '' : `(${cards.length})`}
        </h2>
        {isLoading ? (
          <Skeleton className="h-24 w-full" />
        ) : cards.length === 0 ? (
          <EmptyState title="Der Posteingang ist leer" text="Neue Tickets erscheinen hier. Lege oben das erste an." />
        ) : (
          <ul className="space-y-2">
            {cards.map((card, index) => (
              <TriageRow
                key={card.key}
                card={card}
                selected={current?.key === card.key}
                mode={mode?.key === card.key ? mode.mode : null}
                onToggleMode={(m) => {
                  setSelected(index);
                  actions.mode(m);
                }}
                onClose={() => setMode(null)}
              />
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
