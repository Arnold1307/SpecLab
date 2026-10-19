import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { aiRequest, useModelSelectionPending, type ModelRef } from '@/api/aiModels';
import { getProject } from '@/api/projectApi';
import type { RequirementView } from '@/api/types';
import { usePersona } from '@/app/PersonaProvider';
import { ModelSelector } from '@/features/ai/ModelSelector';
import { Button } from '@/components/ui/button';

type ProposedTicket = {
  clientId: string; title: string; description: string; type: string; priority: string;
  requirementIds: string[]; scenarioIds: string[]; blockedBy: string[];
};
type TicketPreview = {
  previewId: string; specVersionId: string; versionNo: number; modelRef: ModelRef | null; tickets: ProposedTicket[];
};
type Confirmation = {
  previewId: string; specVersionId: string; status: 'COMPLETED' | 'PARTIAL' | 'FAILED';
  tickets: { clientId: string; key: string | null; status: 'CREATED' | 'FAILED'; error: string | null }[];
};

export function TicketBreakdown({ specId, projectId, requirements, available }: {
  specId: string; projectId?: string; requirements: RequirementView[]; available: boolean;
}) {
  const [approved, setApproved] = useState(false);
  const [preview, setPreview] = useState<TicketPreview | null>(null);
  const [result, setResult] = useState<Confirmation | null>(null);
  const [submitted, setSubmitted] = useState(false);
  const { admin } = usePersona();
  const modelSaving = useModelSelectionPending();
  const membership = useQuery({ queryKey: ['project-detail', projectId], enabled: !!projectId,
    queryFn: () => getProject(projectId!),
  });
  const allowed = admin || membership.data?.myRoles.includes('DEV');
  const path = `/api/specs/${encodeURIComponent(specId)}/ticket-breakdown`;
  const generate = useMutation({ mutationFn: () => aiRequest<TicketPreview>(path, {}),
    onSuccess: (data) => { setPreview(data); setApproved(false); setResult(null); confirm.reset(); },
  });
  const confirm = useMutation({ mutationFn: () => aiRequest<Confirmation>(`${path}/confirm`, { previewId: preview!.previewId }),
    onMutate: () => setSubmitted(true),
    onSuccess: setResult,
  });
  const busy = generate.isPending || confirm.isPending;
  const complete = result?.status === 'COMPLETED';
  const labels = new Map<string, string>();
  requirements.forEach((requirement) => {
    if (requirement.id) labels.set(requirement.id, requirement.title ?? requirement.id);
    requirement.scenarios?.forEach((scenario) => { if (scenario.id) labels.set(scenario.id, scenario.title ?? scenario.id); });
  });
  preview?.tickets.forEach((ticket) => labels.set(ticket.clientId, ticket.title));
  if (projectId && membership.data && !allowed) return null;
  return <section aria-label="Ticket-Ableitung" className="space-y-3 rounded-xl border border-border bg-card p-4">
    <h2 className="font-semibold">/to-tickets · Jira-Tickets aus der Spec</h2>
    <p className="text-sm text-muted-foreground">Prüfe Anforderungen, Szenarien und Abhängigkeiten in der Vorschau. Erst deine ausdrückliche Bestätigung legt Tickets in Jira an.</p>
    <ModelSelector purpose="TICKETS" disabled={busy || !available} />
    {!available && <p role="status" className="text-sm text-muted-foreground">Ticket-Ableitung wird bereitgestellt. Vorschau und Bestätigung sind noch nicht verfügbar.</p>}
    {membership.error && <p role="alert" className="text-sm text-destructive">Projektberechtigung konnte nicht geladen werden: {membership.error.message}</p>}
    <Button variant="outline" disabled={!available || busy || modelSaving || submitted || (!!projectId && !allowed)} onClick={() => generate.mutate()}>
      {generate.isPending ? 'Vorschau wird erstellt …' : preview ? 'Neue Vorschau erzeugen' : '/to-tickets · Vorschau erzeugen'}
    </Button>
    {generate.error && <p role="alert" className="text-sm text-destructive">{generate.error.message}</p>}
    {submitted && <p className="text-xs text-muted-foreground">Die bestätigte Vorschau bleibt für Wiederholungen erhalten.</p>}
    {preview && <div className="space-y-3">
      <p className="break-all text-xs text-muted-foreground">Spec v{preview.versionNo} · {preview.specVersionId} · Vorschau {preview.previewId}
        {preview.modelRef && ` · ${preview.modelRef.provider} / ${preview.modelRef.model}`}</p>
      <ol className="space-y-3">{preview.tickets.map((ticket) => {
        const outcome = result?.tickets.find((entry) => entry.clientId === ticket.clientId);
        return <li key={ticket.clientId} className="space-y-2 rounded border border-border p-3 text-sm">
          <h3 className="font-semibold">{ticket.title}</h3>
          <p className="text-xs text-muted-foreground">{ticket.type} · {ticket.priority}</p>
          <p className="whitespace-pre-line">{ticket.description}</p>
          <dl className="space-y-1 text-xs">
            <div><dt className="font-semibold">Anforderungen</dt><dd>{ticket.requirementIds.map((id) => labels.get(id) ?? id).join(', ') || 'Keine zugeordnet'}</dd></div>
            <div><dt className="font-semibold">Szenarien</dt><dd>{ticket.scenarioIds.map((id) => labels.get(id) ?? id).join(', ') || 'Keine zugeordnet'}</dd></div>
            <div><dt className="font-semibold">Abhängig von</dt><dd>{ticket.blockedBy.map((id) => labels.get(id) ?? id).join(', ') || 'Keine Abhängigkeiten'}</dd></div>
          </dl>
          {outcome && <p className={outcome.status === 'FAILED' ? 'text-destructive' : 'text-primary'}>
            {outcome.status === 'CREATED' ? `Angelegt: ${outcome.key ?? 'Jira-Ticket'}` : `Fehlgeschlagen: ${outcome.error ?? 'Unbekannter Fehler'}`}
          </p>}
        </li>;
      })}</ol>
      {!preview.tickets.length && <p className="text-sm">Keine Tickets vorgeschlagen.</p>}
      {result && <p role="status" className="text-sm">{complete ? 'Alle Tickets wurden angelegt.' : 'Nicht alle Tickets wurden angelegt. Beim erneuten Bestätigen werden bereits angelegte Tickets übersprungen.'}</p>}
      {!!preview.tickets.length && !complete && <>
        <label className="flex items-start gap-2 text-sm">
          <input type="checkbox" className="mt-1 size-4" checked={approved} disabled={busy} onChange={(event) => setApproved(event.target.checked)} />
          Ich habe die Vorschau geprüft und bestätige die Anlage dieser Tickets in Jira.
        </label>
        <Button disabled={!approved || busy || !available || (!!projectId && !allowed)} onClick={() => confirm.mutate()}>
          {confirm.isPending ? 'Jira-Tickets werden angelegt …' : result ? 'Fehlgeschlagene Tickets erneut anlegen' : 'Bestätigen & Jira-Tickets anlegen'}
        </Button>
      </>}
      {confirm.error && <p role="alert" className="text-sm text-destructive">{confirm.error.message} Du kannst dieselbe Vorschau erneut bestätigen; bereits angelegte Tickets werden übersprungen.</p>}
    </div>}
  </section>;
}
