package de.acme.speclab.audit.application;

import de.acme.speclab.review.ApprovalView;
import java.util.UUID;

public record TraceApproval(UUID specVersionId, int versionNo, ApprovalView approval) {}
