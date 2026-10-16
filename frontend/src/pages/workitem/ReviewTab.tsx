import { toast } from 'sonner';
import { useComment, useDecide, useQuality, useResolveComment, useReview, useSpec } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { usePersona } from '@/app/PersonaProvider';
import { EmptyState } from '@/shared/EmptyState';
import { QualityLight } from '@/shared/QualityLight';
import { SpecDocument } from '@/features/spec/SpecDocument';
import { ApprovalCard } from '@/features/review/ApprovalCard';
import { CommentThread } from '@/features/review/CommentThread';
import { useItemContext } from './WorkItemLayout';

export default function ReviewTab() {
  const { item } = useItemContext();
  const { persona } = usePersona();
  const { data: spec } = useSpec(item.key);
  const inReview = spec && spec.status !== 'DRAFT';
  const { data: review } = useReview(inReview ? spec.id : undefined);
  const { data: quality } = useQuality(inReview ? spec.id : undefined);
  const comment = useComment(spec?.id ?? '');
  const resolve = useResolveComment();
  const decide = useDecide(spec?.id ?? '');

  if (!spec || !inReview)
    return (
      <EmptyState
        title="Noch nicht eingereicht"
        text="Sobald die Spec eingereicht ist, geben RE und Dev sie hier frei."
      />
    );
  if (!review) return <p role="status">Freigabe wird geladen …</p>;

  const canComment = review.specStatus === 'IN_REVIEW';
  const thread = (id: string, label: string, type: 'REQUIREMENT' | 'SCENARIO') => (
    <CommentThread
      anchorId={id}
      label={label}
      comments={review.comments ?? []}
      canComment={canComment}
      onAdd={(text) => comment.mutateAsync({ anchorType: type, anchorId: id, text })}
      onResolve={(cid) => resolve.mutateAsync(cid)}
    />
  );

  async function onDecide(v: { verdict: 'APPROVED' | 'CHANGES_REQUESTED'; comment?: string }) {
    try {
      await decide.mutateAsync(v);
      toast.success(
        v.verdict === 'APPROVED'
          ? 'Danke – deine Freigabe ist gespeichert.'
          : 'Änderungswunsch gesendet. Die Spec geht zurück in den Entwurf.'
      );
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  return (
    <div className="grid gap-4 lg:grid-cols-[1fr_22rem]">
      <div className="space-y-4">
        {((spec.openPoints?.length ?? 0) > 0 || (quality && quality.overall !== 'GREEN')) && (
          <div role="note" className="rounded-lg bg-open-bg p-3 text-sm text-open">
            Beim Einreichen gab es Hinweise.{' '}
            {(spec.openPoints?.length ?? 0) > 0 && `Offene Punkte: ${spec.openPoints?.join(' · ')}`}
          </div>
        )}
        {quality && <QualityLight report={quality} />}
        <SpecDocument
          spec={spec}
          renderRequirementActions={(r) => thread(r.id, `Anforderung „${r.title}“`, 'REQUIREMENT')}
          renderScenarioActions={(s) => thread(s.id, `Szenario „${s.title}“`, 'SCENARIO')}
        />
      </div>
      <aside className="space-y-4">
        <ApprovalCard review={review} persona={persona} busy={decide.isPending} onDecide={onDecide} />
      </aside>
    </div>
  );
}
