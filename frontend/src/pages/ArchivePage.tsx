import { useMemo, useState } from 'react';
import { useActiveProjectId } from '@/app/projectContext';
import { Link } from 'react-router';
import { Archive, History } from 'lucide-react';
import { useChangelog, useSpec, useWorkItems } from '@/api/hooks';
import type { ChangelogView } from '@/api/stufe2Hooks';
import type { WorkItemView } from '@/api/types';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

export default function ArchivePage() {
  const archiveProjectId = useActiveProjectId();
  const { data: items = [], isPending, error, refetch } = useWorkItems(archiveProjectId);
  const [query, setQuery] = useState('');

  const archived = useMemo(() => {
    const q = query.trim().toLowerCase();
    return items
      .filter((w) => w.stage === 'ARCHIVED')
      .filter((w) => !q || (w.key ?? '').toLowerCase().includes(q) || (w.title ?? '').toLowerCase().includes(q))
      .sort((a, b) => (b.updatedAt ?? '').localeCompare(a.updatedAt ?? ''));
  }, [items, query]);

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-2xl font-semibold">
          <Archive className="size-6 text-primary" aria-hidden /> Archiv
        </h1>
        <p className="text-sm text-muted-foreground">
          Features, deren Spec-Version live gegangen und archiviert ist, mit ihrem Änderungsverlauf. Archivieren geschieht auf der Seite „Versionen, Releases &amp; Archiv“.
        </p>
      </header>

      <div className="flex flex-wrap items-end gap-3">
        <div className="w-full max-w-sm space-y-1">
          <Label htmlFor="archive-search">Suchen nach Schlüssel oder Titel</Label>
          <Input
            id="archive-search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="z. B. SPEC-12 oder Login"
          />
        </div>
        <p className="pb-2 text-sm text-muted-foreground" role="status">
          {isPending ? 'Lade Archiv …' : `${archived.length} archivierte${archived.length === 1 ? 's Feature' : ' Features'}`}
        </p>
      </div>

      {error ? (
        <ErrorNote error={error} onRetry={() => void refetch()} />
      ) : isPending ? null : archived.length === 0 ? (
        <EmptyState
          title="Noch nichts archiviert"
          text={query ? 'Keine archivierten Features passen zur Suche.' : 'Sobald eine Spec-Version archiviert ist, erscheint sie hier.'}
        />
      ) : (
        <ul className="space-y-4">
          {archived.map((item) => (
            <li key={item.id ?? item.key}>
              <ArchivedItemCard item={item} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function ArchivedItemCard({ item }: { item: WorkItemView }) {
  const key = item.key ?? '';
  const { data: spec, error: specError } = useSpec(key);
  const { data: changelog = [], isPending: changelogPending } = useChangelog(spec?.id);

  return (
    <Card>
      <CardHeader className="pb-2">
        <CardTitle className="flex flex-wrap items-center gap-2 text-lg">
          <History className="size-5 text-primary" aria-hidden />
          <span className="font-mono text-sm text-muted-foreground">{key}</span>
          <span>{item.title}</span>
        </CardTitle>
        <div className="flex flex-wrap gap-2 pt-1 text-xs text-muted-foreground">
          {item.type && <Badge variant="outline">{item.type}</Badge>}
          {item.priority && <Badge variant="outline">{item.priority}</Badge>}
          {spec?.versionNo !== undefined && <Badge variant="secondary">Version v{spec.versionNo}</Badge>}
          {item.updatedAt && <span>Zuletzt geändert: {new Date(item.updatedAt).toLocaleString('de-DE')}</span>}
        </div>
      </CardHeader>
      <CardContent className="space-y-3">
        {specError ? (
          <p className="text-sm text-muted-foreground">Für dieses Feature ist keine Spec-Version abrufbar.</p>
        ) : changelogPending && spec?.id ? (
          <p role="status" className="text-sm text-muted-foreground">Lade Changelog …</p>
        ) : (
          <Changelog entries={changelog} />
        )}
        <Link to={`/items/${encodeURIComponent(key)}/spec`} className="text-sm text-primary underline">
          Zum Feature {key} →
        </Link>
      </CardContent>
    </Card>
  );
}

function Changelog({ entries }: { entries: ChangelogView[] }) {
  if (entries.length === 0) {
    return <p className="text-sm text-muted-foreground">Kein Changelog-Eintrag vorhanden.</p>;
  }
  return (
    <ol className="space-y-3 border-t border-border pt-3 text-sm">
      {entries.map((entry) => (
        <li key={entry.id} className="border-l-2 border-primary pl-3">
          <div className="flex items-center justify-between text-xs text-muted-foreground">
            <span>{entry.entryTypeLabel}</span>
            <time dateTime={entry.changedAt}>{new Date(entry.changedAt).toLocaleString('de-DE')}</time>
          </div>
          <p className="font-medium">{entry.title}</p>
          {entry.description && <p className="text-muted-foreground">{entry.description}</p>}
          {entry.changedBy && <p className="text-xs text-muted-foreground">von {entry.changedBy.name}</p>}
        </li>
      ))}
    </ol>
  );
}
