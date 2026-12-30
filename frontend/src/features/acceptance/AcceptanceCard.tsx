export type AcceptanceData = {
  id: string;
  specVersionId: string;
  personaId: string;
  role: string;
  status: string;
  acceptedAt?: string | null;
  retestReason?: string | null;
  comment?: string | null;
};

export function AcceptanceCard({ acceptance }: { acceptance: AcceptanceData }) {
  return (
    <article className="rounded-lg border border-border bg-card p-4 text-foreground shadow-sm">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-base font-semibold">{acceptance.personaId} ({acceptance.role})</h3>
        <span role="status" className="rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium">
          {acceptance.status}
        </span>
      </div>
      {acceptance.comment && (
        <p className="mt-2 text-sm text-muted-foreground">{acceptance.comment}</p>
      )}
      {acceptance.acceptedAt && (
        <time className="mt-3 block text-xs text-muted-foreground">
          {new Date(acceptance.acceptedAt).toLocaleString()}
        </time>
      )}
    </article>
  );
}
