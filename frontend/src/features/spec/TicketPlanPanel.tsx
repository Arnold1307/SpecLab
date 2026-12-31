import { useState } from 'react';
import { type TicketAction, useCreateTickets, useTicketPlan } from '@/api/specPlanApi';
import { Button } from '@/components/ui/button';
import { ErrorNote } from '@/shared/ErrorNote';

const ACTION_LABEL: Record<TicketAction, string> = {
  CREATE: 'Anlegen',
  UPDATE: 'Aktualisieren',
  CLOSE: 'Schließen',
  UNCHANGED: 'Unverändert',
};

/** Ticket-Vorschau einer freigegebenen Spec. Nichts wird angelegt, bevor die Person die Vorschau bestätigt. */
export function TicketPlanPanel({ specVersionId }: { specVersionId: string }) {
  const plan = useTicketPlan(specVersionId);
  const create = useCreateTickets(specVersionId);
  const [checked, setChecked] = useState(false);

  return (
    <section aria-labelledby="ticket-plan-heading" className="space-y-3">
      <h3 id="ticket-plan-heading" className="font-semibold">Tickets aus dieser Spec</h3>
      {plan.isLoading && <p className="text-sm">Vorschau wird geladen…</p>}
      <ErrorNote error={plan.error} />
      <ul className="space-y-2">
        {plan.data?.items.map((item) => (
          <li key={item.requirementKey} className="rounded-md border p-3">
            <div className="flex items-center justify-between gap-2">
              <span className="font-medium">{item.title}</span>
              <span className="text-sm">{ACTION_LABEL[item.action]}</span>
            </div>
            {item.scenarioTitles.length > 0 && (
              <ul className="mt-1 list-disc pl-5 text-sm">
                {item.scenarioTitles.map((s) => <li key={s}>{s}</li>)}
              </ul>
            )}
            {item.blockedBy.length > 0 && <p className="mt-1 text-sm">Blockiert durch: {item.blockedBy.join(', ')}</p>}
          </li>
        ))}
      </ul>
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" checked={checked} onChange={(e) => setChecked(e.target.checked)} />
        Ich habe die Vorschau geprüft
      </label>
      <Button disabled={!checked || create.isPending} onClick={() => void create.mutateAsync().catch(() => undefined)}>
        Tickets anlegen
      </Button>
      <ErrorNote error={create.error} />
    </section>
  );
}
