export type ReleaseData = {
  id: string;
  workItemId: string;
  specVersionId: string;
  status: string;
  releasedAt?: string | null;
  deployedToProdAt?: string | null;
  mergeCommitSha?: string | null;
};

export function ReleaseCard({ release, onTransition }: { release: ReleaseData; onTransition?: (nextStatus: string) => void }) {
  return (
    <article className="rounded-lg border border-border bg-card p-4 text-foreground shadow-sm">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-base font-semibold">Release {release.id}</h3>
        <span role="status" className="rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium">
          {release.status}
        </span>
      </div>
      <div className="mt-4 flex flex-wrap gap-2">
        <button
          type="button"
          onClick={() => onTransition?.('STAGING')}
          className="rounded bg-secondary px-3 py-1.5 text-xs font-medium text-secondary-foreground hover:bg-muted"
        >
          To Staging
        </button>
        <button
          type="button"
          onClick={() => onTransition?.('PRODUCTION')}
          className="rounded bg-primary px-3 py-1.5 text-xs font-medium text-primary-foreground hover:opacity-90"
        >
          To Production
        </button>
      </div>
    </article>
  );
}
