package de.acme.speclab.review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface Reviews {
    List<ApprovalView> approvalsFor(UUID specVersionId);
    Optional<ApprovalView> lastChangeRequest(UUID workItemId);
    List<ReviewCommentView> commentsFor(UUID specVersionId);
}
