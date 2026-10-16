import { Link } from 'react-router';
import { AlertCircle, CheckCircle2, Clock, UserCheck } from 'lucide-react';
import type { BoardCardView } from '@/api/workflowTypes';
import { Button } from '@/components/ui/button';

export function formatTimeInStage(seconds: number): string {
  if (seconds < 60) return '< 1 Min in Phase';
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes} Min in Phase`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} Std in Phase`;
  const days = Math.floor(hours / 24);
  return `${days} ${days === 1 ? 'Tag' : 'Tage'} in Phase`;
}

export type WorkflowBoardCardProps = {
  card: BoardCardView;
  onOpenApproval?: (card: BoardCardView) => void;
};

export function WorkflowBoardCard({ card, onOpenApproval }: WorkflowBoardCardProps) {
  const isGated = card.requiredApprovals > 0;

  return (
    <article
      data-testid={`board-card-${card.ticketKey}`}
      className="group relative flex flex-col justify-between rounded-lg border border-border bg-card p-3.5 shadow-xs transition-all hover:border-primary/50 hover:shadow-sm"
    >
      <div>
        {/* Top meta row */}
        <div className="flex items-center justify-between gap-1 text-xs">
          <Link
            to={`/items/${card.ticketKey}`}
            className="font-mono font-semibold text-primary hover:underline"
          >
            {card.ticketKey}
          </Link>
          <span className="rounded bg-muted px-1.5 py-0.5 text-[11px] font-medium text-muted-foreground uppercase">
            {card.priority}
          </span>
        </div>

        {/* Title */}
        <h3 className="mt-1.5 font-medium text-sm text-foreground line-clamp-2">
          <Link to={`/items/${card.ticketKey}`} className="hover:underline">
            {card.title}
          </Link>
        </h3>
      </div>

      <div className="mt-3 space-y-2 border-t border-border/50 pt-2 text-xs">
        {/* Status flags */}
        <div className="flex flex-wrap items-center gap-1.5">
          {card.paused && (
            <span className="inline-flex items-center gap-1 rounded bg-destructive/15 px-1.5 py-0.5 text-[11px] font-medium text-destructive">
              <AlertCircle className="size-3" aria-hidden />
              Pausiert
            </span>
          )}
          {card.isOverdue && (
            <span className="inline-flex items-center gap-1 rounded bg-warning-bg px-1.5 py-0.5 text-[11px] font-medium text-warning">
              <Clock className="size-3" aria-hidden />
              Überfällig
            </span>
          )}
          {card.gateMet && (
            <span className="inline-flex items-center gap-1 rounded bg-success/15 px-1.5 py-0.5 text-[11px] font-medium text-success">
              <CheckCircle2 className="size-3" aria-hidden />
              Gate erfüllt
            </span>
          )}
          {isGated && !card.gateMet && !card.paused && (
            <span className="text-muted-foreground text-[11px]">
              {card.currentApprovals}/{card.requiredApprovals} Freigaben
            </span>
          )}
        </div>

        {/* Footer info: time in stage and quick actions */}
        <div className="flex items-center justify-between text-[11px] text-muted-foreground">
          <span className="flex items-center gap-1">
            <Clock className="size-3" aria-hidden />
            {formatTimeInStage(card.timeInStageSeconds)}
          </span>

          {isGated && onOpenApproval && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => onOpenApproval(card)}
              className="h-6 gap-1 px-2 text-[11px]"
            >
              <UserCheck className="size-3" aria-hidden />
              Entscheiden
            </Button>
          )}
        </div>
      </div>
    </article>
  );
}
