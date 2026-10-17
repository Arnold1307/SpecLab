import { useState } from 'react';
import { RefreshCw, ShieldAlert, CheckCircle2, ListFilter, Layers } from 'lucide-react';
import { useQueryClient } from '@tanstack/react-query';
import { useWorkflowBoard, workflowKeys } from '@/api/workflowHooks';
import type { BoardCardView } from '@/api/workflowTypes';
import { WorkflowBoardCard } from '@/features/workflow/WorkflowBoardCard';
import { ApprovalModal } from '@/features/workflow/ApprovalModal';
import { TemplateSelector } from '@/features/workflow/TemplateSelector';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';

export default function WorkflowBoardPage() {
  const [filter, setFilter] = useState<'ALL' | 'AWAITING_ME' | 'BLOCKED'>('ALL');
  const [showTemplates, setShowTemplates] = useState(false);
  const [selectedCardForApproval, setSelectedCardForApproval] = useState<BoardCardView | null>(null);

  const qc = useQueryClient();
  const { data, isLoading, isFetching, error, refetch } = useWorkflowBoard(filter);

  const handleOpenApproval = (card: BoardCardView) => {
    setSelectedCardForApproval(card);
  };

  const handleApprovalSuccess = () => {
    qc.invalidateQueries({ queryKey: workflowKeys.all });
  };

  if (isLoading && !data) {
    return (
      <div className="space-y-4">
        <div className="flex gap-2">
          <Skeleton className="h-9 w-40" />
          <Skeleton className="h-9 w-28" />
        </div>
        <div className="flex gap-4 overflow-x-auto">
          <Skeleton className="h-96 w-72 shrink-0 rounded-xl" />
          <Skeleton className="h-96 w-72 shrink-0 rounded-xl" />
          <Skeleton className="h-96 w-72 shrink-0 rounded-xl" />
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="rounded-xl border border-destructive/50 bg-destructive/10 p-5 text-destructive space-y-2">
        <h3 className="font-semibold">Workflow Board konnte nicht geladen werden</h3>
        <p className="text-sm">{(error as any)?.message || 'Unbekannter Serverfehler.'}</p>
        <Button variant="outline" size="sm" onClick={() => refetch()}>
          Erneut versuchen
        </Button>
      </div>
    );
  }

  const counts = data?.counts ?? { total: 0, awaitingMe: 0, blocked: 0 };
  const columns = data?.columns ?? [];

  return (
    <div className="space-y-4" data-testid="workflow-board-page">
      {/* Page Header & Filter Controls */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <h1 className="text-2xl font-semibold tracking-tight">Workflow Board</h1>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={() => refetch()}
            aria-label="Board aktualisieren"
            disabled={isFetching}
            className="size-8 p-0 text-muted-foreground"
          >
            <RefreshCw className={`size-4 ${isFetching ? 'animate-spin' : ''}`} />
          </Button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="button"
            size="sm"
            variant={showTemplates ? 'secondary' : 'outline'}
            onClick={() => setShowTemplates((prev) => !prev)}
            className="gap-1.5"
            aria-expanded={showTemplates}
          >
            <Layers className="size-3.5" aria-hidden />
            {showTemplates ? 'Vorlagen schließen' : 'Vorlagen verwalten'}
          </Button>

          <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Board-Filter">
            <Button
              type="button"
              size="sm"
              variant={filter === 'ALL' ? 'default' : 'outline'}
              aria-pressed={filter === 'ALL'}
              onClick={() => setFilter('ALL')}
              className="gap-1.5"
            >
              <ListFilter className="size-3.5" aria-hidden />
              Alle ({counts.total})
            </Button>

            <Button
              type="button"
              size="sm"
              variant={filter === 'AWAITING_ME' ? 'default' : 'outline'}
              aria-pressed={filter === 'AWAITING_ME'}
              onClick={() => setFilter('AWAITING_ME')}
              className="gap-1.5"
            >
              <CheckCircle2 className="size-3.5" aria-hidden />
              Meine Freigaben ({counts.awaitingMe})
            </Button>

            <Button
              type="button"
              size="sm"
              variant={filter === 'BLOCKED' ? 'default' : 'outline'}
              aria-pressed={filter === 'BLOCKED'}
              onClick={() => setFilter('BLOCKED')}
              className="gap-1.5"
            >
              <ShieldAlert className="size-3.5" aria-hidden />
              Blockiert ({counts.blocked})
            </Button>
          </div>
        </div>
      </div>

      {/* Collapsible Workflow Templates Management Section */}
      {showTemplates && (
        <section
          aria-label="Workflow-Vorlagen verwalten"
          data-testid="manage-templates-section"
          className="rounded-xl border border-border bg-card p-5 space-y-4"
        >
          <div className="flex items-center justify-between border-b border-border pb-3">
            <div>
              <h2 className="text-base font-semibold">Workflow-Vorlagen</h2>
              <p className="text-xs text-muted-foreground">
                Verfügbare Phasen- und Freigabevorlagen einsehen oder neue benutzerdefinierte Vorlagen duplizieren.
              </p>
            </div>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => setShowTemplates(false)}
            >
              Schließen
            </Button>
          </div>
          <TemplateSelector
            onSelectTemplate={(_key) => {}}
            allowClone={true}
          />
        </section>
      )}

      {/* Kanban Board Columns */}
      <div
        className="flex gap-4 overflow-x-auto pb-4 items-start"
        data-testid="workflow-board-columns"
      >
        {columns.map((col) => (
          <section
            key={col.stageId}
            aria-label={`Phase: ${col.stageName}`}
            data-testid={`column-${col.stageId}`}
            className="flex min-w-[280px] w-72 shrink-0 flex-col gap-2 rounded-xl border border-border/80 bg-muted/40 p-3"
          >
            {/* Column Header */}
            <header className="flex items-center justify-between px-1 pb-1 border-b border-border/60">
              <h2 className="font-semibold text-sm truncate">{col.stageName}</h2>
              <span className="rounded-full bg-background px-2 py-0.5 text-xs font-semibold text-muted-foreground border border-border">
                {col.cards.length}
              </span>
            </header>

            {/* Cards */}
            <div className="flex flex-col gap-2.5 min-h-[120px]">
              {col.cards.map((card) => (
                <WorkflowBoardCard
                  key={card.instanceId || card.ticketKey}
                  card={card}
                  onOpenApproval={handleOpenApproval}
                />
              ))}

              {col.cards.length === 0 && (
                <div className="flex h-28 items-center justify-center rounded-lg border border-dashed border-border/60 p-4 text-center text-xs text-muted-foreground">
                  Keine Elemente in dieser Phase
                </div>
              )}
            </div>
          </section>
        ))}

        {columns.length === 0 && (
          <div className="rounded-xl border border-border bg-card p-8 text-center text-sm text-muted-foreground w-full">
            Keine aktiven Workflow-Spalten vorhanden.
          </div>
        )}
      </div>

      {/* Approval Modal */}
      {selectedCardForApproval && (
        <ApprovalModal
          open={Boolean(selectedCardForApproval)}
          featureId={selectedCardForApproval.ticketKey}
          featureTitle={selectedCardForApproval.title}
          currentStageName={selectedCardForApproval.currentStage}
          onClose={() => setSelectedCardForApproval(null)}
          onSuccess={handleApprovalSuccess}
        />
      )}
    </div>
  );
}
