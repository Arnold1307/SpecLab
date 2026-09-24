import { Link } from 'react-router';
import { useTimeline } from '@/api/hooks';
import { Button } from '@/components/ui/button';
import { useItemContext } from './WorkItemLayout';

const NEXT: Record<string, { label: string; path: string }> = {
  DRAFT: { label: 'Werkstatt fortsetzen', path: 'werkstatt' },
  APPROVAL: { label: 'Zur Freigabe', path: 'freigabe' },
  IMPLEMENTATION: { label: 'Spec ansehen', path: 'spec' },
};

export default function OverviewTab() {
  const { item } = useItemContext();
  const { data: timeline = [] } = useTimeline(item.key);
  const next = NEXT[item.stage] ?? { label: 'Spec ansehen', path: 'spec' };
  return (
    <div className="grid gap-6 md:grid-cols-[2fr_1fr]">
      <section className="space-y-3 rounded-xl border border-border bg-card p-5">
        <h2 className="font-semibold">Worum geht es?</h2>
        <p className="whitespace-pre-line">{item.description}</p>
        <Button nativeButton={false} render={<Link to={`/items/${item.key}/${next.path}`} />}>
          {next.label}
        </Button>
      </section>
      <section aria-labelledby="tl" className="rounded-xl border border-border bg-card p-5">
        <h2 id="tl" className="mb-2 font-semibold">Verlauf</h2>
        <ol className="space-y-2 text-sm">
          {timeline.map((t, i) => (
            <li key={i} className="border-l-2 border-border pl-3">
              {t.at && (
                <time className="block text-xs text-muted-foreground" dateTime={t.at}>
                  {new Date(t.at).toLocaleString('de-DE')}
                </time>
              )}
              {t.text}
              {t.personaName ? ` · ${t.personaName}` : ''}
            </li>
          ))}
        </ol>
      </section>
    </div>
  );
}
