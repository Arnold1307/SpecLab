import { useState } from 'react';
import { CheckCircle2, Clock, AlertCircle, CircleDot, User, ArrowRight } from 'lucide-react';
import type { StageInfoView, ApprovalGateStatus, ApprovalDecision } from '@/api/workflowTypes';

export type WorkflowTimelineProps = {
  stages: StageInfoView[];
  currentStageId: string;
  gateStatus?: ApprovalGateStatus | null;
  decisions?: ApprovalDecision[];
  onSelectStage?: (stageId: string) => void;
  selectedStageId?: string;
  className?: string;
};

export function WorkflowTimeline({
  stages,
  currentStageId,
  gateStatus,
  decisions = [],
  onSelectStage,
  selectedStageId,
  className = '',
}: WorkflowTimelineProps) {
  const [internalSelectedStage, setInternalSelectedStage] = useState<string | null>(null);
  const activeSelected = selectedStageId !== undefined ? selectedStageId : internalSelectedStage;

  const currentIndex = stages.findIndex((s) => s.id === currentStageId);

  const handleStageClick = (stageId: string) => {
    if (onSelectStage) {
      onSelectStage(stageId);
    } else {
      setInternalSelectedStage((prev) => (prev === stageId ? null : stageId));
    }
  };

  const getStageState = (index: number) => {
    if (currentIndex === -1) return 'UPCOMING';
    if (index < currentIndex) return 'COMPLETED';
    if (index === currentIndex) return 'CURRENT';
    return 'UPCOMING';
  };

  return (
    <div className={`space-y-4 ${className}`} data-testid="workflow-timeline">
      <ol
        aria-label="Workflow-Phasen"
        className="flex flex-col gap-3 sm:flex-row sm:items-center sm:gap-2 overflow-x-auto pb-2"
      >
        {stages.map((stage, index) => {
          const state = getStageState(index);
          const isCurrent = state === 'CURRENT';
          const isCompleted = state === 'COMPLETED';
          const isSelected = activeSelected === stage.id;

          const isPaused = isCurrent && Boolean(gateStatus?.paused);
          const isGateMet = isCurrent && Boolean(gateStatus?.gateMet);

          return (
            <li
              key={stage.id}
              className="flex sm:flex-1 items-center gap-2"
              aria-current={isCurrent ? 'step' : undefined}
            >
              <button
                type="button"
                onClick={() => handleStageClick(stage.id)}
                aria-expanded={isSelected}
                aria-label={`Phase ${stage.name}: ${isCompleted ? 'Abgeschlossen' : isCurrent ? 'Aktuell' : 'Bevorstehend'}`}
                className={`flex-1 rounded-lg border p-3 text-left transition-all ${
                  isCurrent
                    ? isPaused
                      ? 'border-destructive bg-destructive/10 text-foreground ring-1 ring-destructive'
                      : isGateMet
                        ? 'border-success bg-success/10 text-foreground ring-1 ring-success'
                        : 'border-primary bg-primary/5 text-foreground ring-2 ring-primary/40 shadow-sm'
                    : isCompleted
                      ? 'border-border bg-muted/40 text-foreground hover:bg-muted/70'
                      : 'border-border/60 bg-card/50 text-muted-foreground hover:bg-muted/30'
                } ${isSelected ? 'ring-2 ring-foreground/20' : ''}`}
              >
                <div className="flex items-center justify-between gap-1">
                  <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                    Phase {index + 1}
                  </span>
                  {isCompleted && (
                    <CheckCircle2 className="size-4 text-success" aria-label="Abgeschlossen" />
                  )}
                  {isCurrent && !isPaused && (
                    <Clock className="size-4 text-primary animate-pulse" aria-label="In Bearbeitung" />
                  )}
                  {isCurrent && isPaused && (
                    <AlertCircle className="size-4 text-destructive" aria-label="Pausiert / Nachbesserung" />
                  )}
                  {!isCompleted && !isCurrent && (
                    <CircleDot className="size-4 text-muted-foreground/60" aria-label="Ausstehend" />
                  )}
                </div>

                <div className="mt-1 font-medium text-sm truncate">{stage.name}</div>

                {stage.approvers && stage.approvers.length > 0 && (
                  <div className="mt-2 flex items-center gap-1 text-xs text-muted-foreground">
                    <User className="size-3" aria-hidden />
                    <span>
                      {stage.requiredApprovals}/{stage.approvers.length} Freigaben
                    </span>
                  </div>
                )}
              </button>

              {index < stages.length - 1 && (
                <ArrowRight
                  className="hidden sm:block size-4 text-muted-foreground/40 shrink-0"
                  aria-hidden
                />
              )}
            </li>
          );
        })}
      </ol>

      {/* Expanded stage info drawer/card */}
      {activeSelected && (
        <div
          data-testid="stage-details-panel"
          className="rounded-lg border border-border bg-card p-4 text-sm space-y-3"
        >
          {(() => {
            const stage = stages.find((s) => s.id === activeSelected);
            if (!stage) return null;
            const isCurrent = stage.id === currentStageId;

            return (
              <>
                <div className="flex items-center justify-between border-b border-border pb-2">
                  <div>
                    <h4 className="font-semibold text-base">{stage.name}</h4>
                    {stage.description && (
                      <p className="text-xs text-muted-foreground">{stage.description}</p>
                    )}
                  </div>
                  <span className="rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium">
                    ID: {stage.id}
                  </span>
                </div>

                {stage.approvers && stage.approvers.length > 0 ? (
                  <div className="space-y-2">
                    <div className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">
                      Erforderliche Rollen ({stage.requiredApprovals} von {stage.approvers.length})
                    </div>
                    <ul className="grid gap-2 sm:grid-cols-2">
                      {stage.approvers.map((role) => {
                        // Check if an approval decision exists for this stage if current
                        const stageDecisions = isCurrent ? (gateStatus?.decisions ?? decisions) : [];
                        const roleDecisions = stageDecisions.filter(
                          (d) =>
                            (role === 'role:lead-engineer' && (d.personaId === 'tom' || d.personaId === 'alex' || d.personaId === 'DEV')) ||
                            (role === 'role:product-owner' && (d.personaId === 'paul' || d.personaId === 'po' || d.personaId === 'PO')) ||
                            d.personaId === role.replace('role:', '')
                        );

                        return (
                          <li
                            key={role}
                            className="flex items-center justify-between rounded-md border border-border/80 bg-muted/30 p-2 text-xs"
                          >
                            <span className="font-medium">{role}</span>
                            {roleDecisions.length > 0 ? (
                              <span
                                className={`rounded px-1.5 py-0.5 font-medium ${
                                  roleDecisions.some((d) => d.decision === 'APPROVED')
                                    ? 'bg-success/20 text-success'
                                    : roleDecisions.some((d) => d.decision === 'REJECTED')
                                      ? 'bg-destructive/20 text-destructive'
                                      : 'bg-muted text-muted-foreground'
                                }`}
                              >
                                {roleDecisions[roleDecisions.length - 1].decision}
                              </span>
                            ) : (
                              <span className="text-muted-foreground">Ausstehend</span>
                            )}
                          </li>
                        );
                      })}
                    </ul>
                  </div>
                ) : (
                  <p className="text-xs text-muted-foreground italic">
                    Keine Freigaben für diese Phase erforderlich (automatischer Durchlauf).
                  </p>
                )}

                {stage.timeout && (
                  <div className="text-xs text-muted-foreground">
                    Timeout: {Math.round(stage.timeout / 3600)} Stunden ({stage.timeout} {stage.timeoutUnit ?? 'Sekunden'})
                  </div>
                )}
              </>
            );
          })()}
        </div>
      )}
    </div>
  );
}
