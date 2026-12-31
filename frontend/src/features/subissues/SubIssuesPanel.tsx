import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { useSubIssueMutations, useSubIssues } from '@/api/subIssueApi';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

/** Teilaufgaben eines Tickets: Fortschritt, Liste, neue Teilaufgabe, und Elternteil lösen. */
export function SubIssuesPanel({ itemKey }: { itemKey: string }) {
  const { data, error } = useSubIssues(itemKey);
  const { createChild, detach } = useSubIssueMutations(itemKey);
  const [title, setTitle] = useState('');
  if (error || !data) return null;

  async function add(e: FormEvent) {
    e.preventDefault();
    if (!title.trim()) return;
    try {
      const created = await createChild.mutateAsync({ title: title.trim(), type: 'Task', priority: 'MEDIUM' });
      toast.success(`${created.key} als Teilaufgabe angelegt`);
      setTitle('');
    } catch (err) {
      toast.error((err as ApiError).message);
    }
  }

  const percent = data.total === 0 ? 0 : Math.round((data.done * 100) / data.total);

  return (
    <section aria-labelledby="sub-issues-title" className="space-y-3 rounded-xl border border-border bg-card p-4">
      {data.parent && (
        <p className="flex flex-wrap items-center gap-2 text-sm">
          <span className="text-muted-foreground">Teilaufgabe von</span>
          <Link to={`/items/${data.parent.key}`} className="font-mono hover:underline">{data.parent.key}</Link>
          <span>{data.parent.title}</span>
          <Button size="sm" variant="outline" disabled={detach.isPending} onClick={() => void detach.mutateAsync(itemKey).then(
            () => toast.success('Teilaufgabe gelöst'),
            (err: unknown) => toast.error((err as ApiError).message),
          )}>
            Lösen
          </Button>
        </p>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="sub-issues-title" className="font-semibold">Teilaufgaben</h2>
        {data.total > 0 && <span className="text-sm text-muted-foreground">{data.done} von {data.total} erledigt</span>}
      </div>

      {data.total > 0 && (
        <div role="progressbar" aria-label="Teilaufgaben erledigt" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent} className="h-2 w-full overflow-hidden rounded-full bg-muted">
          <div className="h-full bg-primary transition-all" style={{ width: `${percent}%` }} />
        </div>
      )}

      {data.children.length > 0 && (
        <ul className="divide-y divide-border">
          {data.children.map((child) => (
            <li key={child.key} className="flex items-center gap-3 py-2 text-sm">
              <span className="w-24 shrink-0 font-mono text-xs text-muted-foreground">{child.key}</span>
              <Link to={`/items/${child.key}`} className="flex-1 hover:underline">{child.title}</Link>
              <span className="hidden text-xs text-muted-foreground md:inline">{child.stageHint}</span>
            </li>
          ))}
        </ul>
      )}

      <form onSubmit={add} className="flex flex-wrap items-end gap-2" aria-label="Teilaufgabe anlegen">
        <div className="min-w-60 flex-1">
          <Label htmlFor="sub-issue-title">Neue Teilaufgabe</Label>
          <Input id="sub-issue-title" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Was gehört dazu?" />
        </div>
        <Button type="submit" size="sm" disabled={!title.trim() || createChild.isPending}>Anlegen</Button>
      </form>
    </section>
  );
}
