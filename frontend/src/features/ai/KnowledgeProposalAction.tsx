import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router';
import { aiRequest, useModelSelectionPending, type ModelRef } from '@/api/aiModels';
import type { KnowledgeKind } from '@/api/knowledgeApi';
import { Button } from '@/components/ui/button';
import { ModelSelector } from './ModelSelector';
import { getProject } from '@/api/projectApi';
import { usePersona } from '@/app/PersonaProvider';

type ProposalResult = {
  modelRef: ModelRef;
  summary: string;
  proposals: { id: string; title: string; kind: KnowledgeKind; content: string }[];
};

export function KnowledgeProposalAction({ purpose, endpoint, disabled = false, projectId }: {
  purpose: 'GRILL' | 'RETRO'; endpoint: string; disabled?: boolean; projectId?: string;
}) {
  const client = useQueryClient();
  const modelSaving = useModelSelectionPending();
  const { admin } = usePersona();
  const membership = useQuery({ queryKey: ['project-detail', projectId], enabled: !!projectId,
    queryFn: () => getProject(projectId!),
  });
  const allowedRoles = purpose === 'RETRO' ? ['PO', 'BA', 'RE', 'DEV', 'QA'] : ['PO', 'BA', 'RE', 'DEV'];
  const allowed = admin || membership.data?.myRoles.some((role) => allowedRoles.includes(role));
  const generate = useMutation({
    mutationFn: () => aiRequest<ProposalResult>(endpoint, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: ['knowledge-detail'] }),
  });
  if (projectId && membership.data && !allowed) return null;
  return <section className="space-y-3 rounded-xl border border-border bg-card p-4" aria-label={purpose === 'RETRO' ? 'Spec-Retro' : 'Grill mit Wissensvorschlägen'}>
    <h2 className="font-semibold">{purpose === 'RETRO' ? '/retro · Aus Specs lernen' : '/grill-with-docs · Wissen vorschlagen'}</h2>
    <p className="text-sm text-muted-foreground">{purpose === 'RETRO'
      ? 'Betrachtet Ticket, Werkstatt und Spec-Versionen. Erkenntnisse verbessern künftige Anforderungen und Spec-Kontext.'
      : 'Leitet aus dem bisherigen Dialog Vorschläge für Glossar und Entscheidungen ab.'} Vorschläge werden erst nach menschlicher Annahme zu akzeptiertem Wissen.</p>
    {purpose === 'RETRO' && <ModelSelector purpose="RETRO" disabled={generate.isPending} />}
    <Button variant="outline" disabled={disabled || generate.isPending || modelSaving || (!!projectId && !allowed)} onClick={() => generate.mutate()}>
      {generate.isPending ? 'Vorschläge werden erstellt …' : purpose === 'RETRO' ? '/retro starten' : '/grill-with-docs starten'}
    </Button>
    {generate.error && <p role="alert" className="text-sm text-destructive">{generate.error.message}</p>}
    {generate.data && <div aria-live="polite" className="space-y-2">
      <p className="text-xs text-muted-foreground">{generate.data.modelRef.provider} / {generate.data.modelRef.model}</p>
      <p className="whitespace-pre-line text-sm">{generate.data.summary}</p>
      {generate.data.proposals.length ? <ul className="space-y-2">{generate.data.proposals.map((proposal) => <li key={proposal.id} className="rounded bg-muted p-3 text-sm">
        <h3 className="font-medium">{proposal.title} · {proposal.kind}</h3>
        <p className="text-xs text-muted-foreground">Vorschlag · noch kein KI-Kontext</p>
        <p className="mt-1 whitespace-pre-line">{proposal.content}</p>
      </li>)}</ul> : <p className="text-sm">Keine neuen Wissensvorschläge.</p>}
      <Link className="text-sm text-primary underline" to={projectId ? `/wissen?projectId=${encodeURIComponent(projectId)}&tab=proposals` : '/wissen?tab=proposals'}>Vorschläge in der Wissensbasis prüfen</Link>
    </div>}
  </section>;
}
