import { Link } from 'react-router';
import { useActiveProjectId } from '@/app/projectContext';
import { CheckCircle2, Inbox, MessagesSquare, FlaskConical, Wrench, Eye } from 'lucide-react';
import { useMyDay } from '@/api/hooks';
import { Card, CardContent } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

const ICON = { TRIAGE: Inbox, APPROVE: CheckCircle2, CONTINUE_WORKSHOP: MessagesSquare, ACCEPT: FlaskConical, IMPLEMENT: Wrench, WATCH: Eye } as const;

function greeting() {
  const h = new Date().getHours();
  return h < 11 ? 'Guten Morgen' : h < 18 ? 'Hallo' : 'Guten Abend';
}

export default function MyDayPage() {
  const myDayProjectId = useActiveProjectId();
  const { data, isLoading, error, refetch } = useMyDay(myDayProjectId);
  // Without this branch a failed request would leave the skeleton on screen forever.
  if (error) return <ErrorNote error={error} onRetry={() => void refetch()} />;
  if (isLoading || !data) return <Skeleton className="h-40 w-full" />;
  const { persona, tasks, stats } = data;
  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">{greeting()}, {persona.name}</h1>
        <p className="text-muted-foreground">{tasks.length === 0 ? 'Gerade wartet nichts auf dich.' : `${tasks.length} Dinge warten auf dich`}</p>
      </div>

      <dl className="grid grid-cols-2 gap-3 md:grid-cols-4">
        {[['In Arbeit', stats.inWork], ['Warten auf Freigabe', stats.awaitingApproval], ['In Abnahme', stats.inAcceptance], ['Diese Woche live', stats.liveThisWeek]]
          .map(([label, value]) => (
            <div key={label as string} className="rounded-xl border border-border bg-card p-4">
              <dt className="text-sm text-muted-foreground">{label}</dt>
              <dd className="text-2xl font-semibold">{value}</dd>
            </div>
          ))}
      </dl>

      <section aria-labelledby="todo">
        <h2 id="todo" className="mb-2 text-lg font-semibold">Deine nächsten Schritte</h2>
        {tasks.length === 0 ? (
          <div className="space-y-3">
            <EmptyState title="Alles erledigt" text="Lege ein neues Feature an oder schau aufs Board." />
            <div className="flex flex-wrap justify-center gap-4 text-sm">
              <Link className="underline underline-offset-4" to="/neu/feature">Feature anlegen</Link>
              <Link className="underline underline-offset-4" to="/board">Board öffnen</Link>
            </div>
          </div>
        ) : (
          <ul className="space-y-2">
            {tasks.map((t) => {
              const Icon = ICON[t.kind as keyof typeof ICON] ?? Eye;
              return (
                <li key={`${t.kind}-${t.key}`}>
                  <Link to={t.link} className="block rounded-xl focus-visible:outline-2">
                    <Card className="transition hover:border-primary">
                      <CardContent className="flex items-center gap-3 p-4">
                        <Icon className="size-5 text-primary" aria-hidden />
                        <div className="flex-1">
                          <p className="font-medium">{t.key} · {t.title}</p>
                          <p className="text-sm text-muted-foreground">{t.text}</p>
                        </div>
                        <span aria-hidden className="text-primary">→</span>
                      </CardContent>
                    </Card>
                  </Link>
                </li>
              );
            })}
          </ul>
        )}
      </section>
    </div>
  );
}
