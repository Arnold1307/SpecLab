import { useState } from 'react';
import { type RequirementDependencies, useSetDependencies } from '@/api/specPlanApi';
import { Button } from '@/components/ui/button';
import { ErrorNote } from '@/shared/ErrorNote';

/** Abhängigkeiten („blockiert durch“) einer Anforderung in der Entwurfsversion. Nur andere Anforderungen zur Auswahl. */
export function DependencyEditor({
  vid,
  requirement,
  others,
}: {
  vid: string;
  requirement: RequirementDependencies;
  others: RequirementDependencies[];
}) {
  const save = useSetDependencies(vid);
  const [open, setOpen] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const candidates = others.filter((o) => o.requirementKey && o.requirementKey !== requirement.requirementKey);

  // Beim Öffnen immer vom gespeicherten Stand ausgehen; verworfene Änderungen bleiben nicht hängen.
  const openEditor = () => {
    setSelected(requirement.dependsOn ?? []);
    save.reset();
    setOpen(true);
  };

  const toggle = (key: string) =>
    setSelected((current) => (current.includes(key) ? current.filter((k) => k !== key) : [...current, key]));

  const submit = () => {
    if (!requirement.id) return;
    // Nur Schlüssel, die noch zur Auswahl stehen; ein veralteter Verweis würde jede Speicherung blockieren.
    const dependsOn = selected.filter((k) => candidates.some((c) => c.requirementKey === k));
    void save.mutateAsync({ requirementId: requirement.id, dependsOn }).then(
      () => setOpen(false),
      () => undefined,
    );
  };

  if (!open) {
    return (
      <Button size="sm" variant="ghost" aria-expanded={false} onClick={openEditor}>
        Abhängigkeiten
      </Button>
    );
  }

  return (
    <form
      className="mt-2 space-y-2 rounded-md border p-3"
      onSubmit={(e) => {
        e.preventDefault();
        submit();
      }}
    >
      <fieldset className="space-y-1">
        <legend className="text-sm font-medium">Blockiert durch</legend>
        {candidates.length === 0 && <p className="text-sm">Keine anderen Anforderungen vorhanden.</p>}
        {candidates.map((c) => (
          <label key={c.requirementKey} className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              className="size-4"
              checked={selected.includes(c.requirementKey!)}
              onChange={() => toggle(c.requirementKey!)}
            />
            {c.title}
          </label>
        ))}
      </fieldset>
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={save.isPending}>Abhängigkeiten speichern</Button>
        <Button type="button" size="sm" variant="ghost" onClick={() => setOpen(false)}>Abbrechen</Button>
      </div>
      <ErrorNote error={save.error} />
    </form>
  );
}
