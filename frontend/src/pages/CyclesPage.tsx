import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { Repeat } from 'lucide-react';
import { useActiveProjectId } from '@/app/projectContext';
import { useCycleMutations, useCycles, type CycleItem, type CycleView } from '@/api/cycleApi';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

const STATE_LABEL: Record<CycleView['state'], string> = { PLANNED: 'Geplant', ACTIVE: 'Läuft', CLOSED: 'Abgeschlossen' };

function isoDate(d: Date): string {
  return d.toISOString().slice(0, 10);
}

/** Nächster Montag als Startvorschlag; Standarddauer zwei Wochen. */
function defaultRange(): { from: string; to: string } {
  const start = new Date();
  const daysUntilMonday = (8 - start.getDay()) % 7 || 7;
  start.setDate(start.getDate() + daysUntilMonday);
  const end = new Date(start);
  end.setDate(end.getDate() + 13);
  return { from: isoDate(start), to: isoDate(end) };
}

function ProgressBar({ value }: { value: number }) {
  return (
    <div role="progressbar" aria-label="Fortschritt" aria-valuemin={0} aria-valuemax={100} aria-valuenow={value} className="h-2 w-full overflow-hidden rounded-full bg-muted">
      <div className="h-full bg-primary transition-all" style={{ width: `${value}%` }} />
    </div>
  );
}

function ItemSelect({
  item,
  cycles,
  onMove,
  disabled,
}: {
  item: CycleItem;
  cycles: CycleView[];
  onMove: (cycleId: string | null) => void;
  disabled: boolean;
}) {
  const targets = cycles.filter((c) => c.state !== 'CLOSED');
  return (
    <select
      aria-label={`${item.key} verschieben`}
      className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm"
      value={item.cycleId ?? ''}
      disabled={disabled}
      onChange={(e) => onMove(e.target.value === '' ? null : e.target.value)}
    >
      <option value="">Backlog</option>
      {targets.map((c) => (
        <option key={c.id} value={c.id}>{c.name}</option>
      ))}
    </select>
  );
}

function CreateForm({ projectId }: { projectId?: string }) {
  const { create } = useCycleMutations();
  const range = defaultRange();
  const [name, setName] = useState('');
  const [from, setFrom] = useState(range.from);
  const [to, setTo] = useState(range.to);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!projectId) return;
    try {
      await create.mutateAsync({ projectId, name: name.trim(), startsOn: from, endsOn: to });
      toast.success(`Zyklus „${name.trim()}“ geplant`);
      setName('');
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <form onSubmit={submit} className="grid gap-3 md:grid-cols-[2fr_1fr_1fr_auto] md:items-end" aria-label="Neuen Zyklus planen">
      <div>
        <Label htmlFor="cycle-name">Name</Label>
        <Input id="cycle-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="z. B. Sprint 12" />
      </div>
      <div>
        <Label htmlFor="cycle-from">Start</Label>
        <Input id="cycle-from" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
      </div>
      <div>
        <Label htmlFor="cycle-to">Ende</Label>
        <Input id="cycle-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
      </div>
      <Button type="submit" disabled={!name.trim() || !from || !to || create.isPending}>Zyklus planen</Button>
    </form>
  );
}

function CycleCard({ cycle, cycles }: { cycle: CycleView; cycles: CycleView[] }) {
  const { start, close, assign } = useCycleMutations();
  const [confirming, setConfirming] = useState(false);
  const busy = start.isPending || close.isPending || assign.isPending;
  const open = cycle.items.filter((i) => i.stage !== 'PRODUCTION' && i.stage !== 'RELEASED' && i.stage !== 'ARCHIVED');

  async function run(action: () => Promise<unknown>, success: string) {
    try {
      await action();
      toast.success(success);
      setConfirming(false);
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <Card data-testid={`cycle-${cycle.id}`}>
      <CardContent className="space-y-3 p-4">
        <div className="flex flex-wrap items-start gap-3">
          <div className="min-w-0 flex-1">
            <p className="text-xs text-muted-foreground">{STATE_LABEL[cycle.state]} · {cycle.startsOn} bis {cycle.endsOn}</p>
            <h2 className="font-semibold">{cycle.name}</h2>
          </div>
          {cycle.state === 'PLANNED' && (
            <Button size="sm" disabled={busy} onClick={() => void run(() => start.mutateAsync(cycle.id), `${cycle.name} gestartet`)}>
              Starten
            </Button>
          )}
          {cycle.state === 'ACTIVE' && !confirming && (
            <Button size="sm" variant="outline" disabled={busy} onClick={() => setConfirming(true)}>
              Abschließen
            </Button>
          )}
        </div>
        {cycle.state !== 'PLANNED' && (
          <div className="space-y-1">
            <ProgressBar value={cycle.stats.progress} />
            <p className="text-xs text-muted-foreground">
              {cycle.stats.progress} % · {cycle.stats.done} von {cycle.stats.total} erledigt · {cycle.stats.inProgress} in Arbeit
            </p>
          </div>
        )}
        {confirming && (
          <div className="flex flex-wrap items-center gap-2 rounded-lg bg-muted p-3 text-sm">
            <span>
              {open.length} offene Tickets wandern in den nächsten geplanten Zyklus oder zurück ins Backlog.
            </span>
            <Button size="sm" onClick={() => void run(async () => {
              const result = await close.mutateAsync(cycle.id);
              toast.message(`${result.moved} verschoben${result.nextCycle ? ` nach „${result.nextCycle}“` : ''}, ${result.released} ins Backlog`);
            }, `${cycle.name} abgeschlossen`)}>
              Ja, abschließen
            </Button>
            <Button size="sm" variant="outline" onClick={() => setConfirming(false)}>Abbrechen</Button>
          </div>
        )}
        {cycle.items.length > 0 && (
          <ul className="divide-y divide-border">
            {cycle.items.map((item) => (
              <li key={item.key} className="flex items-center gap-3 py-2 text-sm">
                <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{item.key}</span>
                <Link to={`/items/${item.key}`} className="flex-1 hover:underline">{item.title}</Link>
                <span className="hidden text-xs text-muted-foreground md:inline">{item.stageHint}</span>
                <ItemSelect item={item} cycles={cycles} disabled={busy || cycle.state === 'CLOSED'} onMove={(id) => void assign.mutateAsync({ key: item.key, cycleId: id })} />
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}

export default function CyclesPage() {
  const projectId = useActiveProjectId();
  const { data, error, isLoading, refetch } = useCycles(projectId);
  const { assign } = useCycleMutations();
  if (error) return <ErrorNote error={error as ApiError} onRetry={() => void refetch()} />;
  if (isLoading || !data) return <Skeleton className="h-40 w-full" />;
  const cycles = data.cycles;
  const active = cycles.find((c) => c.state === 'ACTIVE');
  const planned = cycles.filter((c) => c.state === 'PLANNED');
  const past = cycles.filter((c) => c.state === 'CLOSED');

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-2xl font-semibold"><Repeat className="size-6" aria-hidden /> Zyklen</h1>
        <p className="text-sm text-muted-foreground">
          Zeitfenster von ein bis acht Wochen. Offene Tickets wandern beim Abschluss automatisch in den nächsten Zyklus.
          Erledigt zählt 100 %, begonnen 25 %.
        </p>
      </header>

      <Card>
        <CardContent className="p-4">
          <CreateForm projectId={projectId} />
        </CardContent>
      </Card>

      {cycles.length === 0 && (
        <EmptyState title="Noch kein Zyklus" text="Plane oben den ersten Zyklus. Danach kannst du Tickets zuordnen." />
      )}

      {active && <section aria-labelledby="cycle-active"><h2 id="cycle-active" className="mb-2 text-lg font-semibold">Laufend</h2><CycleCard cycle={active} cycles={cycles} /></section>}

      {planned.length > 0 && (
        <section aria-labelledby="cycle-planned" className="space-y-3">
          <h2 id="cycle-planned" className="text-lg font-semibold">Geplant</h2>
          {planned.map((c) => <CycleCard key={c.id} cycle={c} cycles={cycles} />)}
        </section>
      )}

      {data.backlog.length > 0 && (
        <section aria-labelledby="cycle-backlog" className="space-y-2">
          <h2 id="cycle-backlog" className="text-lg font-semibold">Backlog ({data.backlog.length})</h2>
          <ul className="divide-y divide-border rounded-xl border border-border bg-card">
            {data.backlog.map((item) => (
              <li key={item.key} className="flex items-center gap-3 px-4 py-2 text-sm">
                <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{item.key}</span>
                <Link to={`/items/${item.key}`} className="flex-1 hover:underline">{item.title}</Link>
                <select
                  aria-label={`${item.key} in Zyklus einplanen`}
                  className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm"
                  value=""
                  disabled={cycles.every((c) => c.state === 'CLOSED')}
                  onChange={(e) => {
                    if (!e.target.value) return;
                    void assign.mutateAsync({ key: item.key, cycleId: e.target.value }).then(
                      () => toast.success(`${item.key} eingeplant`),
                      (err: unknown) => toast.error((err as ApiError).message),
                    );
                  }}
                >
                  <option value="">Einplanen …</option>
                  {cycles.filter((c) => c.state !== 'CLOSED').map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </li>
            ))}
          </ul>
        </section>
      )}

      {past.length > 0 && (
        <section aria-labelledby="cycle-past" className="space-y-3">
          <h2 id="cycle-past" className="text-lg font-semibold">Abgeschlossen</h2>
          {past.map((c) => <CycleCard key={c.id} cycle={c} cycles={cycles} />)}
        </section>
      )}
    </div>
  );
}
