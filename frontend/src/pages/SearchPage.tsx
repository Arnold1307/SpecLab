import { useState, type FormEvent, Fragment } from 'react';
import { Link } from 'react-router';
import { Search } from 'lucide-react';
import { useProjectOptional } from '@/app/projectContext';
import { useProjectSearch, type SearchHit, type SearchTypeFilter } from '@/api/searchApi';
import { ErrorNote } from '@/shared/ErrorNote';
import { EmptyState } from '@/shared/EmptyState';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

/** Splits a snippet at the [[ ]] markers; odd segments are matches and render as <mark>. */
export function Highlighted({ text }: { text: string }) {
  return (
    <>
      {text.split(/\[\[|\]\]/).map((part, i) =>
        i % 2 === 1 ? <mark key={i} className="rounded bg-primary/20 px-0.5">{part}</mark> : <Fragment key={i}>{part}</Fragment>,
      )}
    </>
  );
}

function hitLink(hit: SearchHit): string {
  return hit.type === 'SPEC' ? `/items/${hit.source.replace(/^Spec /, '')}/spec` : '/wissen';
}

export default function SearchPage() {
  const project = useProjectOptional()?.activeProject ?? null;
  const [input, setInput] = useState('');
  const [query, setQuery] = useState('');
  const [filterType, setFilterType] = useState<SearchTypeFilter>('ALL');
  const search = useProjectSearch(project?.id ?? null, query, filterType);

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    setQuery(input.trim());
  }

  return (
    <section className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold">Suche</h1>
        <p className="text-sm text-muted-foreground">
          Durchsucht freigegebene Specs und angenommenes Wissen{project ? ` im Projekt ${project.name}` : ''}.
        </p>
      </header>

      <form onSubmit={onSubmit} role="search" className="flex flex-wrap items-end gap-3">
        <div className="min-w-64 flex-1 space-y-1">
          <Label htmlFor="search-query">Suchbegriff</Label>
          <Input id="search-query" value={input} onChange={(e) => setInput(e.target.value)} placeholder="z. B. Zahlung, Übergabe, Retry" />
        </div>
        <Button type="submit" disabled={input.trim().length < 2 || !project}>
          <Search className="size-4" aria-hidden /> Suchen
        </Button>
      </form>

      {!project && <p className="text-sm">Bitte wähle zuerst ein Projekt aus.</p>}
      {search.isError && <ErrorNote error={search.error} onRetry={() => void search.refetch()} />}
      {search.isFetching && <p role="status" className="text-sm">Suche läuft …</p>}

      {query.length >= 2 && (
        <div role="group" aria-label="Ergebnistyp filtern" className="flex items-center gap-2">
          <span className="text-xs font-medium text-muted-foreground">Filter:</span>
          <Button
            type="button"
            size="sm"
            variant={filterType === 'ALL' ? 'default' : 'outline'}
            onClick={() => setFilterType('ALL')}
          >
            Alle
          </Button>
          <Button
            type="button"
            size="sm"
            variant={filterType === 'SPEC' ? 'default' : 'outline'}
            onClick={() => setFilterType('SPEC')}
          >
            Specs
          </Button>
          <Button
            type="button"
            size="sm"
            variant={filterType === 'KNOWLEDGE' ? 'default' : 'outline'}
            onClick={() => setFilterType('KNOWLEDGE')}
          >
            Wissen
          </Button>
        </div>
      )}

      {query.length >= 2 && search.data && search.data.length === 0 && (
        <EmptyState title="Keine Treffer" text={`Zu „${query}“ gibt es im Projekt keine freigegebenen Inhalte.`} />
      )}

      {search.data && search.data.length > 0 && (
        <ol className="space-y-3" aria-label="Suchtreffer">
          {search.data.map((hit) => (
            <li key={`${hit.type}-${hit.id}`} className="rounded-lg border border-border p-4">
              <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                <span>{hit.type === 'SPEC' ? 'Spec' : 'Wissen'}</span>
                <span>· {hit.source}</span>
                {hit.versionNo != null && <span>· Version {hit.versionNo}</span>}
              </div>
              <Link to={hitLink(hit)} className="font-medium text-primary underline">{hit.title}</Link>
              <p className="mt-1 text-sm"><Highlighted text={hit.snippet} /></p>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
