import { Fragment, useState } from 'react';
import { ErrorNote } from '@/shared/ErrorNote';
import { useSpecComparison, type ChangedField, type TextChange } from '@/api/specCompareApi';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { wordDiff } from '@/lib/wordDiff';

const FIELD_LABEL: Record<ChangedField, string> = {
  TITLE: 'Titel',
  TEXT: 'Text',
  SOURCES: 'Quellen',
  DEPENDENCIES: 'Abhängigkeiten',
  SCENARIOS: 'Szenarien',
};

/** Compares the shown version with another version of the same work item. */
export function SpecComparePanel({ specId, versions }: { specId: string; versions: { id?: string; versionNo?: number }[] }) {
  const others = versions.filter((v): v is { id: string; versionNo?: number } => !!v.id && v.id !== specId);
  const [otherId, setOtherId] = useState<string | undefined>(others[0]?.id);
  const comparison = useSpecComparison(specId, otherId);
  if (others.length === 0) return null;

  return (
    <section aria-labelledby="compare-heading" className="space-y-3 rounded-lg border border-border p-4">
      <div className="flex flex-wrap items-center gap-3">
        <h3 id="compare-heading" className="text-sm font-semibold">Versionsvergleich</h3>
        <Label htmlFor="compare-with">Vergleichen mit</Label>
        <Select value={otherId ?? ''} onValueChange={(val: string | null) => val && setOtherId(val)}>
          <SelectTrigger id="compare-with" className="w-56">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {others.map((v) => (
              <SelectItem key={v.id} value={v.id}>v{v.versionNo}</SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>

      {comparison.error && <ErrorNote error={comparison.error} onRetry={() => void comparison.refetch()} />}
      {comparison.isLoading && <p role="status" className="text-sm">Vergleich wird geladen …</p>}
      {comparison.data && <ComparisonDetails c={comparison.data} />}
    </section>
  );
}

/** Word diff of one changed text. Removed and added words are marked by style and by a screen-reader label. */
function TextDiffBlock({ change }: { change: TextChange }) {
  const segments = wordDiff(change.before, change.after);
  return (
    <div className="rounded border border-border bg-muted/40 p-2">
      <p className="text-xs font-medium text-muted-foreground">{{ TITLE: 'Titel', TEXT: 'Text', WHY: 'Warum', WHAT: 'Was' }[change.field]}</p>
      <p className="whitespace-pre-wrap">
        {segments.map((s, i) => {
          if (s.kind === 'same') return <span key={i}>{s.text}</span>;
          if (s.kind === 'removed') {
            return <del key={i} className="bg-red-100 text-red-900 line-through dark:bg-red-950 dark:text-red-200"><span className="sr-only">entfernt: </span>{s.text}</del>;
          }
          return <ins key={i} className="bg-green-100 text-green-900 no-underline dark:bg-green-950 dark:text-green-200"><span className="sr-only">ergänzt: </span>{s.text}</ins>;
        })}
      </p>
    </div>
  );
}

function ComparisonDetails({ c }: { c: NonNullable<ReturnType<typeof useSpecComparison>['data']> }) {
  const nothing = !c.purposeChanged && !c.scopeChanged && c.addedRequirements.length === 0 &&
    c.removedRequirements.length === 0 && c.changedRequirements.length === 0 &&
    c.addedAssumptions.length === 0 && c.removedAssumptions.length === 0;
  if (nothing) return <p className="text-sm">v{c.fromVersion} und v{c.toVersion} unterscheiden sich nicht.</p>;

  return (
    <div className="space-y-3 text-sm">
      <p className="font-medium">v{c.fromVersion} → v{c.toVersion}</p>
      <ul className="list-disc space-y-1 pl-5">
        {c.purposeChanged && (c.purposeChange
          ? <li className="list-none space-y-2"><span className="font-medium">Warum wurde geändert.</span><TextDiffBlock change={c.purposeChange} /></li>
          : <li>Warum wurde geändert.</li>)}
        {c.scopeChanged && (c.scopeChange
          ? <li className="list-none space-y-2"><span className="font-medium">Was wurde geändert.</span><TextDiffBlock change={c.scopeChange} /></li>
          : <li>Was wurde geändert.</li>)}
        {c.addedRequirements.map((r) => <li key={`add-${r}`}>Neue Anforderung: {r}</li>)}
        {c.removedRequirements.map((r) => <li key={`rem-${r}`}>Entfernte Anforderung: {r}</li>)}
        {c.changedRequirements.map((r) => (
          <Fragment key={`chg-${r.requirement}`}>
            <li>
              Geändert: {r.requirement} ({r.fields.map((f) => FIELD_LABEL[f]).join(', ')})
            </li>
            {r.textChanges.length > 0 && (
              <li className="list-none space-y-2 pl-0">
                {r.textChanges.map((t) => (
                  <TextDiffBlock key={t.field} change={t} />
                ))}
              </li>
            )}
            {r.fields.includes('SOURCES') && (
              <li className="list-none pl-0">
                <p className="font-medium">Quellen geändert</p>
                <div className="grid gap-2 sm:grid-cols-2">
                  <p><span className="font-medium">Vorher:</span> {r.sourcesBefore.length ? r.sourcesBefore.join(', ') : 'Keine Quellen'}</p>
                  <p><span className="font-medium">Nachher:</span> {r.sourcesAfter.length ? r.sourcesAfter.join(', ') : 'Keine Quellen'}</p>
                </div>
              </li>
            )}
          </Fragment>
        ))}
        {c.addedAssumptions.map((a) => <li key={`aadd-${a}`}>Neue Annahme: {a}</li>)}
        {c.removedAssumptions.map((a) => <li key={`arem-${a}`}>Entfernte Annahme: {a}</li>)}
      </ul>
    </div>
  );
}
