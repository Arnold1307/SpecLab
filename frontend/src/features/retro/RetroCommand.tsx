import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { useSpec } from '@/api/hooks';
import { useStartRetro } from '@/api/retroApi';
import { useModelSelectionPending } from '@/api/aiModels';
import { getProject } from '@/api/projectApi';
import { usePersona } from '@/app/PersonaProvider';
import { Button } from '@/components/ui/button';
import { ModelSelector } from '@/features/ai/ModelSelector';

const RETRO_ROLES = ['PO', 'BA', 'RE', 'DEV', 'QA', 'PROJECT_ADMIN'];

/**
 * Slash-Befehl /retro im Arbeitspunkt: startet eine echte Retro über
 * POST /api/work-items/{key}/retros (persistierter Lauf, siehe RetroTab).
 */
export function RetroCommand({ workItemKey, projectId }: { workItemKey: string; projectId?: string }) {
  const { data: spec } = useSpec(workItemKey);
  const start = useStartRetro(workItemKey);
  const modelSaving = useModelSelectionPending();
  const { admin } = usePersona();
  const membership = useQuery({
    queryKey: ['project-detail', projectId],
    enabled: !!projectId,
    queryFn: () => getProject(projectId!),
  });
  const allowed = admin || membership.data?.myRoles.some((role) => RETRO_ROLES.includes(role));
  // Fail closed: nothing is shown until the membership answer says the person may start a retro.
  if (projectId && (membership.isPending || !allowed)) return null;

  const hasApproved = !!spec?.versions?.some((v) => v.status === 'APPROVED');
  return (
    <section aria-label="Spec-Retro" className="space-y-3 rounded-xl border border-border bg-card p-4">
      <h2 className="font-semibold">/retro · Aus Specs lernen</h2>
      <p className="text-sm text-muted-foreground">
        Betrachtet Ticket, Werkstatt und Spec-Versionen. Erkenntnisse verbessern künftige Anforderungen und Spec-Kontext.
        Vorschläge werden erst nach menschlicher Annahme zu akzeptiertem Wissen.
      </p>
      <ModelSelector purpose="RETRO" disabled={start.isPending} />
      <div className="flex flex-wrap items-center gap-3">
        <Button
          variant="outline"
          size="sm"
          disabled={!hasApproved || start.isPending || modelSaving || (!!projectId && !allowed)}
          onClick={() => start.mutate({ notes: [] })}
        >
          {start.isPending ? 'Die KI wertet die Spur aus …' : '/retro starten'}
        </Button>
        {start.isSuccess && (
          <Link className="text-sm text-primary underline" to={`/items/${workItemKey}/retro`}>
            Lauf im Retro-Tab ansehen →
          </Link>
        )}
      </div>
      {!hasApproved && (
        <p className="text-xs text-muted-foreground">Eine Retro ist möglich, sobald eine Spec-Version freigegeben ist.</p>
      )}
      {start.isError && <p role="alert" className="text-sm text-destructive">{(start.error as Error).message}</p>}
    </section>
  );
}
