import { useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  History,
  Play,
  RotateCcw,
  ShieldAlert,
  UserCheck,
} from 'lucide-react';
import { useWorkflowStatus, useWorkflowHistory, useResubmitWorkflow, useTransitionWorkflow } from '@/api/workflowHooks';
import { ErrorNote } from '@/shared/ErrorNote';
import type { WorkflowStatusView } from '@/api/workflowTypes';
import { WorkflowTimeline } from './WorkflowTimeline';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';

export type WorkflowStatusProps = {
  featureId?: string;
  initialStatus?: WorkflowStatusView;
  onOpenApprovalModal?: () => void;
  className?: string;
};

export function WorkflowStatus({
  featureId,
  initialStatus,
  onOpenApprovalModal,
  className = '',
}: WorkflowStatusProps) {
  const [showHistory, setShowHistory] = useState(false);

  const { data: fetchedStatus, isLoading, error, refetch } = useWorkflowStatus(initialStatus ? undefined : featureId);
  const status = initialStatus ?? fetchedStatus;

  const resolvedId = status?.workItemId || status?.ticketKey || featureId;
  const { data: history = [], isLoading: isLoadingHistory } = useWorkflowHistory(
    showHistory && resolvedId ? resolvedId : undefined
  );

  const resubmitMutation = useResubmitWorkflow();
  const transitionMutation = useTransitionWorkflow();

  if (isLoading && !status) {
    return <Skeleton className="h-48 w-full rounded-xl" />;
  }

  if (error) {
    return (
      <div className="space-y-2 text-sm">
        <p className="font-medium text-destructive">Workflow-Status konnte nicht geladen werden.</p>
        <ErrorNote error={error} onRetry={() => void refetch()} />
      </div>
    );
  }

  if (!status) {
    return null;
  }

  const stages = status.stages ?? [];
  const currentStageInfo = stages.find((s) => s.id === status.currentStage);
  const currentStageIndex = stages.findIndex((s) => s.id === status.currentStage);
  const nextStageInfo = currentStageIndex >= 0 && currentStageIndex < stages.length - 1
    ? stages[currentStageIndex + 1]
    : null;

  const isPaused = Boolean(status.paused || status.currentGate?.paused || status.gateStatus?.paused);
  const isGateMet = Boolean(status.currentGate?.met ?? status.gateStatus?.gateMet);
  const requiredCount = status.currentGate?.requiredApprovals ?? status.gateStatus?.requiredApprovals ?? currentStageInfo?.requiredApprovals ?? 0;
  const currentCount = status.currentGate?.approvedCount ?? status.gateStatus?.approvalCount ?? 0;
  const decisions = status.decisions ?? status.latestDecisions ?? [];

  const handleResubmit = () => {
    if (resolvedId) {
      resubmitMutation.mutate(resolvedId);
    }
  };

  const handleAdvance = () => {
    if (resolvedId && nextStageInfo) {
      transitionMutation.mutate({
        featureId: resolvedId,
        payload: { targetStage: nextStageInfo.id },
      });
    }
  };

  return (
    <article
      data-testid="workflow-status"
      className={`rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm space-y-5 ${className}`}
    >
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <div className="flex items-center gap-2">
            <h3 className="text-lg font-semibold tracking-tight">Freigabe-Workflow</h3>
            <span className="rounded-full bg-secondary px-2.5 py-0.5 text-xs font-medium text-secondary-foreground">
              {status.templateKey}
            </span>
          </div>
          <p className="mt-0.5 text-xs text-muted-foreground">
            Eigener Gate-Prozess. Er läuft unabhängig von der Ticket-Phase oben und wechselt nur bei einer bewussten Entscheidung.
          </p>
          <p className="mt-0.5 text-xs text-muted-foreground">
            Gate-Phase seit{' '}
            {new Date(status.stageEnteredAt).toLocaleString('de-DE', {
              dateStyle: 'medium',
              timeStyle: 'short',
            })}
          </p>
        </div>

        <div className="flex items-center gap-2">
          {isPaused && (
            <span
              role="status"
              aria-label="Pausiert (Nachbesserung)"
              className="inline-flex items-center gap-1.5 rounded-full bg-destructive/15 px-2.5 py-1 text-xs font-semibold text-destructive"
            >
              <AlertCircle className="size-3.5" aria-hidden />
              Pausiert (Nachbesserung)
            </span>
          )}
          {status.blocked && (
            <span
              role="status"
              aria-label="Blockiert / Überfällig"
              className="inline-flex items-center gap-1.5 rounded-full bg-warning-bg px-2.5 py-1 text-xs font-semibold text-warning"
            >
              <ShieldAlert className="size-3.5" aria-hidden />
              Blockiert / Überfällig
            </span>
          )}
          {!isPaused && isGateMet && requiredCount === 0 && (
            <span
              role="status"
              aria-label="Keine Freigabe nötig in dieser Phase"
              className="inline-flex items-center gap-1.5 rounded-full bg-muted px-2.5 py-1 text-xs font-semibold text-muted-foreground"
            >
              <CheckCircle2 className="size-3.5" aria-hidden />
              Keine Freigabe nötig
            </span>
          )}
          {!isPaused && isGateMet && requiredCount > 0 && (
            <span
              role="status"
              aria-label={`Gate erfüllt (${currentCount}/${requiredCount})`}
              className="inline-flex items-center gap-1.5 rounded-full bg-success/15 px-2.5 py-1 text-xs font-semibold text-success"
            >
              <CheckCircle2 className="size-3.5" aria-hidden />
              Gate erfüllt ({currentCount}/{requiredCount})
            </span>
          )}
          {!isPaused && !isGateMet && (
            <span
              role="status"
              aria-label="In Bearbeitung"
              className="inline-flex items-center gap-1.5 rounded-full bg-primary/10 px-2.5 py-1 text-xs font-semibold text-primary"
            >
              <Clock className="size-3.5" aria-hidden />
              In Bearbeitung
            </span>
          )}
        </div>
      </div>

      {/* Embedded Timeline */}
      <WorkflowTimeline
        stages={stages}
        currentStageId={status.currentStage}
        gateStatus={status.currentGate ?? status.gateStatus}
        decisions={decisions}
      />

      {/* Current Gate / Approvals summary if applicable */}
      {requiredCount > 0 && (
        <div className="rounded-lg border border-border/70 bg-muted/20 p-4 space-y-3">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Freigaben für Phase: {currentStageInfo?.name ?? status.currentStage}
            </span>
            <span className="text-xs font-medium">
              {currentCount} von {requiredCount} erforderlich
            </span>
          </div>

          <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
            <div
              className={`h-full transition-all duration-300 ${isGateMet ? 'bg-success' : 'bg-primary'}`}
              style={{
                width: `${Math.min(100, Math.round((currentCount / requiredCount) * 100))}%`,
              }}
            />
          </div>

          {decisions.length > 0 && (
            <div className="space-y-1.5 pt-1">
              <span className="text-xs font-medium text-muted-foreground">Letzte Entscheidungen:</span>
              <ul className="space-y-1">
                {decisions.map((d) => (
                  <li
                    key={d.id}
                    className="flex flex-wrap items-center justify-between rounded bg-card/60 px-2 py-1 text-xs border border-border/50"
                  >
                    <div className="flex items-center gap-2">
                      <span className="font-semibold">{d.personaId}</span>
                      {d.comment && (
                        <span className="text-muted-foreground italic truncate max-w-xs">
                          "{d.comment}"
                        </span>
                      )}
                    </div>
                    <span
                      className={`font-semibold ${
                        d.decision === 'APPROVED'
                          ? 'text-success'
                          : d.decision === 'REJECTED'
                            ? 'text-destructive'
                            : 'text-muted-foreground'
                      }`}
                    >
                      {d.decision}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      {/* Action Bar */}
      <div className="flex flex-wrap items-center justify-between gap-2 pt-1 border-t border-border">
        <div className="flex flex-wrap gap-2">
          {onOpenApprovalModal && (requiredCount > 0 || (currentStageInfo?.approvers && currentStageInfo.approvers.length > 0)) && (
            <Button
              type="button"
              variant="default"
              size="sm"
              onClick={onOpenApprovalModal}
              className="gap-1.5"
            >
              <UserCheck className="size-4" aria-hidden />
              Freigabe entscheiden
            </Button>
          )}

          {isPaused && (
            <Button
              type="button"
              variant="destructive"
              size="sm"
              onClick={handleResubmit}
              disabled={resubmitMutation.isPending}
              className="gap-1.5"
            >
              <RotateCcw className="size-4" aria-hidden />
              {resubmitMutation.isPending ? 'Reiche ein...' : 'Nachbessern & Re-submitten'}
            </Button>
          )}

          {isGateMet && nextStageInfo && (
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={handleAdvance}
              disabled={transitionMutation.isPending}
              className="gap-1.5"
            >
              <Play className="size-4" aria-hidden />
              {transitionMutation.isPending
                ? 'Wechsle Phase...'
                : `In Phase "${nextStageInfo.name}" wechseln`}
            </Button>
          )}
        </div>

        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => setShowHistory((prev) => !prev)}
          className="gap-1.5 text-muted-foreground"
        >
          <History className="size-4" aria-hidden />
          {showHistory ? 'Verlauf ausblenden' : 'Verlauf anzeigen'}
        </Button>
      </div>

      {/* Audit History Panel */}
      {showHistory && (
        <section
          aria-label="Workflow-Historie"
          data-testid="workflow-history-section"
          className="rounded-lg border border-border bg-muted/10 p-4 space-y-2"
        >
          <h4 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-2">
            Audit-Verlauf ({history.length} Einträge)
          </h4>
          {isLoadingHistory ? (
            <p className="text-xs text-muted-foreground">Lade Verlauf...</p>
          ) : history.length === 0 ? (
            <p className="text-xs text-muted-foreground italic">Noch keine Einträge vorhanden.</p>
          ) : (
            <ol className="space-y-2">
              {history.map((evt) => (
                <li key={evt.id} className="border-l-2 border-primary/50 pl-3 text-xs space-y-0.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-foreground">{evt.eventType}</span>
                    <time className="text-muted-foreground">
                      {new Date(evt.createdAt).toLocaleString('de-DE')}
                    </time>
                  </div>
                  <div className="text-muted-foreground">
                    Ausgelöst durch: <span className="font-medium">{evt.triggeredBy}</span>
                  </div>
                  {evt.details && (
                    <div className="font-mono text-[11px] text-muted-foreground bg-muted/40 p-1 rounded overflow-x-auto">
                      {evt.details}
                    </div>
                  )}
                </li>
              ))}
            </ol>
          )}
        </section>
      )}
    </article>
  );
}
