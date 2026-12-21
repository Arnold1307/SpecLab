import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { Map as MapIcon } from 'lucide-react';
import { useActiveProjectId } from '@/app/projectContext';
import { useCycles } from '@/api/cycleApi';
import { useRoadmap, useRoadmapItems, useRoadmapMutations, type Milestone } from '@/api/roadmapApi';
import type { ApiError } from '@/api/problem';
import { isOverdue, positionPercent, timelineRange, todayPercent } from '@/features/roadmap/timeline';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

const DONE_STAGES = ['PRODUCTION', 'RELEASED', 'ARCHIVED'];

function isoToday(): string {
  const d = new Date();
  return new Date(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate())).toISOString().slice(0, 10);
}

/** Zeitachse: Zyklen oben als Bänder, je Meilenstein eine Zeile mit Marker am Zieltermin. */
function Timeline({ milestones, cycles }: { milestones: Milestone[]; cycles: { id: string; name: string; startsOn: string; endsOn: string; state: string }[] }) {
  const [today] = useState(() => new Date());
  const range = timelineRange(
    [...milestones.map((m) => m.targetOn), ...cycles.flatMap((c) => [c.startsOn, c.endsOn])],
    today,
  );
  const todayLine = todayPercent(today, range);
  const todayIso = new Date(Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())).toISOString().slice(0, 10);
  return (
    <div className="space-y-2 overflow-x-auto rounded-xl border border-border bg-card p-4" data-testid="roadmap-timeline">
      {cycles.length > 0 && (
        <div className="relative h-7">
          <span className="absolute left-0 top-0 w-40 text-xs text-muted-foreground">Zyklen</span>
          <div className="absolute inset-x-0 top-0 h-7 pl-40">
            <div className="relative h-full">
              {cycles.filter((c) => c.state !== 'CLOSED').map((c) => {
                const left = positionPercent(c.startsOn, range);
                const width = Math.max(1, positionPercent(c.endsOn, range) - left);
                return (
                  <div
                    key={c.id}
                    title={`${c.name}: ${c.startsOn} bis ${c.endsOn}`}
                    className={`absolute top-1 h-5 overflow-hidden rounded px-1 text-[10px] leading-5 ${c.state === 'ACTIVE' ? 'bg-primary/80 text-primary-foreground' : 'bg-muted-foreground/20'}`}
                    style={{ left: `${left}%`, width: `${width}%` }}
                  >
                    {c.name}
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}
      {milestones.map((m) => {
        const pos = positionPercent(m.targetOn, range);
        const overdue = isOverdue(m.targetOn, m.progress.percent, today);
        const colour = m.progress.percent === 100 ? 'bg-primary' : overdue ? 'bg-danger' : 'bg-muted-foreground';
        return (
          <div key={m.id} className="relative flex h-10 items-center" data-testid={`milestone-row-${m.id}`}>
            <div className="w-40 shrink-0 pr-2 text-xs">
              <p className="truncate font-medium">{m.name}</p>
              <p className={overdue ? 'text-danger' : 'text-muted-foreground'}>{m.targetOn} · {m.progress.percent} %</p>
            </div>
            <div className="relative h-full flex-1">
              <div className="absolute inset-x-0 top-1/2 h-px bg-border" />
              <div
                role="img"
                aria-label={`${m.name}, Ziel ${m.targetOn}, ${m.progress.percent} % erledigt${overdue ? ', überfällig' : ''}`}
                className={`absolute top-1/2 size-4 -translate-x-1/2 -translate-y-1/2 rounded-full ${colour}`}
                style={{ left: `${pos}%` }}
              />
            </div>
          </div>
        );
      })}
      <p className="pl-40 pt-1 text-xs text-muted-foreground">
        <span className="inline-block" style={{ marginLeft: `${todayLine}%` }}>▲ heute ({todayIso})</span>
      </p>
    </div>
  );
}

function MilestoneCard({ milestone, milestones }: { milestone: Milestone; milestones: Milestone[] }) {
  const { update, assign } = useRoadmapMutations();
  const [name, setName] = useState(milestone.name);
  const [target, setTarget] = useState(milestone.targetOn);
  const [description, setDescription] = useState(milestone.description ?? '');
  const dirty = name !== milestone.name || target !== milestone.targetOn || description !== (milestone.description ?? '');

  async function save() {
    try {
      await update.mutateAsync({ id: milestone.id, name: name.trim(), description: description.trim() || undefined, targetOn: target });
      toast.success(`${name.trim()} gespeichert`);
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <Card data-testid={`milestone-${milestone.id}`}>
      <CardContent className="space-y-3 p-4">
        <div className="grid gap-3 md:grid-cols-[2fr_1fr_auto] md:items-end">
          <div>
            <Label htmlFor={`ms-name-${milestone.id}`}>Name</Label>
            <Input id={`ms-name-${milestone.id}`} value={name} onChange={(e) => setName(e.target.value)} />
          </div>
          <div>
            <Label htmlFor={`ms-target-${milestone.id}`}>Zieltermin</Label>
            <Input id={`ms-target-${milestone.id}`} type="date" value={target} onChange={(e) => setTarget(e.target.value)} />
          </div>
          <Button size="sm" disabled={!dirty || !name.trim() || update.isPending} onClick={() => void save()}>Speichern</Button>
        </div>
        <div>
          <Label htmlFor={`ms-desc-${milestone.id}`}>Beschreibung</Label>
          <textarea id={`ms-desc-${milestone.id}`} rows={2} className="w-full rounded-lg border border-input bg-transparent px-2.5 py-2 text-sm" value={description} onChange={(e) => setDescription(e.target.value)} />
        </div>
        <div className="space-y-1">
          <div role="progressbar" aria-label={`Fortschritt ${milestone.name}`} aria-valuemin={0} aria-valuemax={100} aria-valuenow={milestone.progress.percent} className="h-2 w-full overflow-hidden rounded-full bg-muted">
            <div className="h-full bg-primary transition-all" style={{ width: `${milestone.progress.percent}%` }} />
          </div>
          <p className="text-xs text-muted-foreground">{milestone.progress.done} von {milestone.progress.total} Tickets erledigt</p>
        </div>
        {milestone.items.length > 0 && (
          <ul className="divide-y divide-border">
            {milestone.items.map((item) => (
              <li key={item.key} className="flex items-center gap-3 py-2 text-sm">
                <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{item.key}</span>
                <Link to={`/items/${item.key}`} className="flex-1 hover:underline">{item.title}</Link>
                <select
                  aria-label={`${item.key} verschieben`}
                  className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm"
                  value={milestone.id}
                  onChange={(e) => void assign.mutateAsync({ key: item.key, milestoneId: e.target.value || null })}
                >
                  <option value="">Ohne Meilenstein</option>
                  {milestones.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
                </select>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}

export default function RoadmapPage() {
  const projectId = useActiveProjectId();
  const roadmap = useRoadmap(projectId);
  const itemsQuery = useRoadmapItems(projectId);
  const cycles = useCycles(projectId);
  const { create, assign } = useRoadmapMutations();
  const [name, setName] = useState('');
  const [target, setTarget] = useState(() => isoToday());
  const [description, setDescription] = useState('');

  if (roadmap.error) return <ErrorNote error={roadmap.error as ApiError} onRetry={() => void roadmap.refetch()} />;
  if (roadmap.isLoading || !roadmap.data) return <Skeleton className="h-40 w-full" />;

  const milestones = roadmap.data;
  const assigned = new Set(milestones.flatMap((m) => m.items.map((i) => i.key)));
  const unassigned = (itemsQuery.data ?? []).filter((w) => !assigned.has(w.key) && !DONE_STAGES.includes(w.stage));

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!projectId || !name.trim()) return;
    try {
      await create.mutateAsync({ projectId, name: name.trim(), description: description.trim() || undefined, targetOn: target });
      toast.success(`Meilenstein „${name.trim()}“ angelegt`);
      setName('');
      setDescription('');
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-2xl font-semibold"><MapIcon className="size-6" aria-hidden /> Roadmap</h1>
        <p className="text-sm text-muted-foreground">
          Meilensteine mit Zieltermin, die Tickets dorthin führen. Der Marker zeigt den Termin: grau geplant, rot überfällig,
          blau erledigt. Oben stehen die Zyklen.
        </p>
      </header>

      {milestones.length === 0 ? (
        <EmptyState title="Noch kein Meilenstein" text="Lege unten den ersten Meilenstein mit Zieltermin an." />
      ) : (
        <Timeline milestones={milestones} cycles={cycles.data?.cycles ?? []} />
      )}

      <Card>
        <CardContent className="p-4">
          <form onSubmit={submit} className="grid gap-3 md:grid-cols-[2fr_1fr_auto] md:items-end" aria-label="Neuen Meilenstein anlegen">
            <div>
              <Label htmlFor="ms-new-name">Name</Label>
              <Input id="ms-new-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="z. B. Beta für Kunden" />
            </div>
            <div>
              <Label htmlFor="ms-new-target">Zieltermin</Label>
              <Input id="ms-new-target" type="date" value={target} onChange={(e) => setTarget(e.target.value)} />
            </div>
            <Button type="submit" disabled={!name.trim() || !target || create.isPending}>Meilenstein anlegen</Button>
            <div className="md:col-span-3">
              <Label htmlFor="ms-new-desc">Beschreibung (optional)</Label>
              <textarea id="ms-new-desc" rows={2} className="w-full rounded-lg border border-input bg-transparent px-2.5 py-2 text-sm" value={description} onChange={(e) => setDescription(e.target.value)} />
            </div>
          </form>
        </CardContent>
      </Card>

      {milestones.map((m) => (
        <MilestoneCard key={`${m.id}-${m.targetOn}-${m.name}-${m.description ?? ''}`} milestone={m} milestones={milestones} />
      ))}

      {unassigned.length > 0 && (
        <section aria-labelledby="roadmap-unassigned" className="space-y-2">
          <h2 id="roadmap-unassigned" className="text-lg font-semibold">Ohne Meilenstein ({unassigned.length})</h2>
          <ul className="divide-y divide-border rounded-xl border border-border bg-card">
            {unassigned.map((w) => (
              <li key={w.key} className="flex items-center gap-3 px-4 py-2 text-sm">
                <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{w.key}</span>
                <Link to={`/items/${w.key}`} className="flex-1 hover:underline">{w.title}</Link>
                <select
                  aria-label={`${w.key} einem Meilenstein zuordnen`}
                  className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm"
                  value=""
                  disabled={milestones.length === 0}
                  onChange={(e) => {
                    if (!e.target.value) return;
                    void assign.mutateAsync({ key: w.key, milestoneId: e.target.value }).then(
                      () => toast.success(`${w.key} zugeordnet`),
                      (err: unknown) => toast.error((err as ApiError).message),
                    );
                  }}
                >
                  <option value="">Zuordnen …</option>
                  {milestones.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
                </select>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
