export type ApprovalData = {
  id: string;
  specVersionId: string;
  personaId: string;
  role: string;
  verdict: string;
  comment?: string | null;
  at: string;
};

export function ApprovalCard({ approval }: { approval: ApprovalData }) {
  return (
    <article className="rounded-lg border border-border bg-card p-4 text-foreground shadow-sm">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-base font-semibold">{approval.personaId} ({approval.role})</h3>
        <span role="status" className="rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium">
          {approval.verdict}
        </span>
      </div>
      {approval.comment && (
        <p className="mt-2 text-sm text-muted-foreground">{approval.comment}</p>
      )}
      <time className="mt-3 block text-xs text-muted-foreground">
        {new Date(approval.at).toLocaleString()}
      </time>
    </article>
  );
}
