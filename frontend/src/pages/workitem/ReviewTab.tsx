import { useState } from 'react';
import { useComment, useQuality, useResolveComment, useReview, useSpec } from '@/api/hooks';
import { EmptyState } from '@/shared/EmptyState';
import { QualityLight } from '@/shared/QualityLight';
import { SpecDocument } from '@/features/spec/SpecDocument';
import { CommentThread } from '@/features/review/CommentThread';
import { WorkflowStatus } from '@/features/workflow/WorkflowStatus';
import { ApprovalModal } from '@/features/workflow/ApprovalModal';
import { useItemContext } from './WorkItemLayout';
import { ErrorNote } from '@/shared/ErrorNote';
import type { ApiError } from '@/api/problem';

export default function ReviewTab() {
  const { item } = useItemContext();
  const [isApprovalOpen, setIsApprovalOpen] = useState(false);
  const specQuery = useSpec(item.key);
  const { data: spec } = specQuery;
  const inReview = spec && spec.status !== 'DRAFT';
  const reviewQuery = useReview(inReview ? spec.id : undefined);
  const qualityQuery = useQuality(inReview ? spec.id : undefined);
  const { data: review } = reviewQuery;
  const { data: quality } = qualityQuery;
  const comment = useComment(spec?.id ?? '');
  const resolve = useResolveComment();

  if (specQuery.isLoading) return <p role="status">Spec wird geladen …</p>;
  if (specQuery.error) return <ErrorNote error={specQuery.error as ApiError} onRetry={() => void specQuery.refetch()} />;
  if (!spec || !inReview)
    return (
      <EmptyState
        title="Noch nicht eingereicht"
        text="Sobald die Spec eingereicht ist, geben RE und Dev sie hier frei."
      />
    );
  if (reviewQuery.isLoading) return <p role="status">Freigabe wird geladen …</p>;
  if (reviewQuery.error) return <ErrorNote error={reviewQuery.error as ApiError} onRetry={() => void reviewQuery.refetch()} />;
  if (!review) return null;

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

  return (
    <div className="space-y-6">
      {/* Previous change request banner */}
      {review.previousChangeRequest && (
        <div role="alert" className="rounded-lg bg-blocked-bg p-3 text-sm text-blocked">
          {review.previousChangeRequest.personaName} hat Änderungen angefordert: „
          {review.previousChangeRequest.comment}“
        </div>
      )}

      {/* Submission notes and quality lights */}
      {((spec.openPoints?.length ?? 0) > 0 || (quality && quality.overall !== 'GREEN')) && (
        <div role="note" className="rounded-lg bg-open-bg p-3 text-sm text-open">
          Beim Einreichen gab es Hinweise.{' '}
          {(spec.openPoints?.length ?? 0) > 0 && `Offene Punkte: ${spec.openPoints?.join(' · ')}`}
        </div>
      )}
      {quality && <QualityLight report={quality} />}
      {qualityQuery.error && <ErrorNote error={qualityQuery.error as ApiError} onRetry={() => void qualityQuery.refetch()} />}

      {/* Workflow Engine Status & Approvals */}
      <WorkflowStatus
        featureId={item.key}
        onOpenApprovalModal={() => setIsApprovalOpen(true)}
      />

      {/* Spec Requirement & Scenario Document */}
      <SpecDocument
        spec={spec}
        renderRequirementActions={(r) => thread(r.id, `Anforderung „${r.title}“`, 'REQUIREMENT')}
        renderScenarioActions={(s) => thread(s.id, `Szenario „${s.title}“`, 'SCENARIO')}
      />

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
