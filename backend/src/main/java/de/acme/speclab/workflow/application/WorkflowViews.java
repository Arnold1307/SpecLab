package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WorkflowViews {
    private WorkflowViews() {}

    public record TemplateView(
            UUID id,
            String templateKey,
            String name,
            String version,
            String definition,
            Instant createdAt,
            Instant updatedAt) {}

    public record WorkflowStatusView(
            UUID instanceId,
            UUID workItemId,
            UUID templateId,
            String templateKey,
            String templateName,
            String currentStage,
            Instant stageEnteredAt,
            boolean paused,
            List<StageInfoView> stages,
            ApprovalGateStatusView currentGate,
            List<ApprovalDecisionView> decisions) {}

    public record StageInfoView(
            String id,
            String name,
            String description,
            List<String> approvers,
            int requiredApprovals,
            Long timeout,
            String timeoutUnit,
            String status) {}

    public record ApprovalGateStatusView(
            String stage,
            int requiredApprovals,
            long approvedCount,
            boolean met) {}

    public record ApprovalDecisionView(
            UUID id,
            String personaId,
            Decision decision,
            String comment,
            Instant decidedAt) {}

    public record WorkflowEventView(
            UUID id,
            UUID workflowInstanceId,
            String eventType,
            String fromStage,
            String toStage,
            TriggeredBy triggeredBy,
            String details,
            Instant createdAt) {}

    public record PendingApprovalView(
            UUID workflowInstanceId,
            UUID workItemId,
            String workItemKey,
            String workItemTitle,
            String currentStage,
            Instant stageEnteredAt,
            int requiredApprovals,
            long approvedCount) {}

    public record WorkflowBoardView(
            List<BoardColumnView> columns,
            BoardCountsView counts) {}

    public record BoardColumnView(
            String stage,
            String label,
            List<BoardCardView> cards) {}

    public record BoardCardView(
            UUID workflowInstanceId,
            UUID workItemId,
            String key,
            String title,
            String priority,
            String category,
            String currentStage,
            Instant stageEnteredAt,
            boolean paused,
            boolean awaitingUser,
            long approvedCount,
            int requiredApprovals) {}

    public record BoardCountsView(
            int total,
            int awaitingMe,
            int blocked) {}
}
