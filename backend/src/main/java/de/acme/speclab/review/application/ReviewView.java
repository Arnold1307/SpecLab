package de.acme.speclab.review.application;

import de.acme.speclab.review.ApprovalView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReviewView(UUID specVersionId, String specStatus, List<ApprovalView> approvals, List<String> missingRoles,
                         List<CommentView> comments, ApprovalView previousChangeRequest) {
    public record CommentView(UUID id, String anchorType, UUID anchorId, String personaId, String personaName,
                              String text, boolean resolved, Instant createdAt) {}
}
