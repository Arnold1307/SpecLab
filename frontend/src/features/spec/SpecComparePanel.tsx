import { useState } from 'react';
import { ErrorNote } from '@/shared/ErrorNote';
import { useSpecComparison, type ChangedField } from '@/api/specCompareApi';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';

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

function ComparisonDetails({ c }: { c: NonNullable<ReturnType<typeof useSpecComparison>['data']> }) {
  const nothing = !c.purposeChanged && !c.scopeChanged && c.addedRequirements.length === 0 &&
    c.removedRequirements.length === 0 && c.changedRequirements.length === 0 &&
    c.addedAssumptions.length === 0 && c.removedAssumptions.length === 0;
  if (nothing) return <p className="text-sm">v{c.fromVersion} und v{c.toVersion} unterscheiden sich nicht.</p>;

  return (
    <div className="space-y-3 text-sm">
      <p className="font-medium">v{c.fromVersion} → v{c.toVersion}</p>
      <ul className="list-disc space-y-1 pl-5">
        {c.purposeChanged && <li>Warum wurde geändert.</li>}
        {c.scopeChanged && <li>Was wurde geändert.</li>}
        {c.addedRequirements.map((r) => <li key={`add-${r}`}>Neue Anforderung: {r}</li>)}
        {c.removedRequirements.map((r) => <li key={`rem-${r}`}>Entfernte Anforderung: {r}</li>)}
        {c.changedRequirements.map((r) => (
          <li key={`chg-${r.requirement}`}>
            Geändert: {r.requirement} ({r.fields.map((f) => FIELD_LABEL[f]).join(', ')})
          </li>
        ))}
        {c.addedAssumptions.map((a) => <li key={`aadd-${a}`}>Neue Annahme: {a}</li>)}
        {c.removedAssumptions.map((a) => <li key={`arem-${a}`}>Entfernte Annahme: {a}</li>)}
      </ul>
    </div>
  );
}
