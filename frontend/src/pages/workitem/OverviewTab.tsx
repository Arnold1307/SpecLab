import { errorMessage } from '@/api/problem';
import { useState } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { useTimeline } from '@/api/hooks';
import { useWorkflowStatus, useStartWorkflow } from '@/api/workflowHooks';
import { WorkflowStatus } from '@/features/workflow/WorkflowStatus';
import { ApprovalModal } from '@/features/workflow/ApprovalModal';
import { TemplateSelector } from '@/features/workflow/TemplateSelector';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { useItemContext } from './WorkItemLayout';

const NEXT: Record<string, { label: string; path: string }> = {
  DRAFT: { label: 'Werkstatt fortsetzen', path: 'werkstatt' },
  APPROVAL: { label: 'Zur Freigabe', path: 'freigabe' },
  IMPLEMENTATION: { label: 'Spec ansehen', path: 'spec' },
};

export default function OverviewTab() {
  const { item } = useItemContext();
  const { data: timeline = [] } = useTimeline(item.key);
  const {
    data: workflowStatus,
    isLoading: isWorkflowLoading,
    error: workflowError,
  } = useWorkflowStatus(item.key);

  const startWorkflowMutation = useStartWorkflow();
  const [selectedTemplateKey, setSelectedTemplateKey] = useState<string>('standard-approval');
  const [isApprovalOpen, setIsApprovalOpen] = useState(false);

  const next = NEXT[item.stage] ?? { label: 'Spec ansehen', path: 'spec' };
  const hasWorkflow = Boolean(workflowStatus && !workflowError);

  const handleStartWorkflow = async () => {
    if (!selectedTemplateKey) return;
    try {
      await startWorkflowMutation.mutateAsync({
        featureId: item.key,
        payload: { templateKey: selectedTemplateKey },
      });
      toast.success('Workflow erfolgreich gestartet.');
    } catch (e) {
      toast.error(errorMessage(e) || 'Fehler beim Starten des Workflows.');
    }
  };

  return (
    <div className="grid gap-6 md:grid-cols-[2fr_1fr]">
      <div className="space-y-6">
        <section className="space-y-3 rounded-xl border border-border bg-card p-5">
          <h2 className="font-semibold">Worum geht es?</h2>
          <p className="whitespace-pre-line">{item.description}</p>
          <Button nativeButton={false} render={<Link to={`/items/${item.key}/${next.path}`} />}>
            {next.label}
          </Button>
        </section>

        {/* Workflow Section */}
        {isWorkflowLoading ? (
          <Skeleton className="h-48 w-full rounded-xl" />
        ) : hasWorkflow ? (
          <WorkflowStatus
            featureId={item.key}
            initialStatus={workflowStatus}
            onOpenApprovalModal={() => setIsApprovalOpen(true)}
          />
        ) : (
          <section
            aria-label="Workflow-Initialisierung"
            data-testid="start-workflow-section"
            className="space-y-4 rounded-xl border border-border bg-card p-5"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
              <div>
                <h3 className="font-semibold text-base">Workflow starten</h3>
                <p className="text-xs text-muted-foreground">
                  Für dieses Feature ist noch kein Workflow aktiv. Wähle eine Vorlage, um die Freigaben zu konfigurieren.
                </p>
              </div>
              <Button
                type="button"
                disabled={!selectedTemplateKey || startWorkflowMutation.isPending}
                onClick={handleStartWorkflow}
              >
                {startWorkflowMutation.isPending ? 'Starte...' : 'Workflow starten'}
              </Button>
            </div>
            <TemplateSelector
              selectedTemplateKey={selectedTemplateKey}
              onSelectTemplate={setSelectedTemplateKey}
            />
          </section>
        )}
      </div>

      <section aria-labelledby="tl" className="rounded-xl border border-border bg-card p-5 h-fit">
        <h2 id="tl" className="mb-2 font-semibold">Verlauf</h2>
        <ol className="space-y-2 text-sm">
          {timeline.map((t, i) => (
            <li key={i} className="border-l-2 border-border pl-3">
              {t.at && (
                <time className="block text-xs text-muted-foreground" dateTime={t.at}>
                  {new Date(t.at).toLocaleString('de-DE')}
                </time>
              )}
              {t.text}
              {t.personaName ? ` · ${t.personaName}` : ''}
            </li>
          ))}
        </ol>
      </section>

      {/* Approval Modal */}
      <ApprovalModal
        open={isApprovalOpen}
        featureId={item.key}
        featureTitle={item.title}
        onClose={() => setIsApprovalOpen(false)}
      />
    </div>
  );
}
