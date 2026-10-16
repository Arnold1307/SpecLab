package de.acme.speclab.workflow.api;

import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class WorkflowDtos {
    private WorkflowDtos() {}

    public record CreateTemplateRequest(
            @NotBlank(message = "templateKey must not be blank") String templateKey,
            @NotBlank(message = "name must not be blank") String name,
            @NotBlank(message = "version must not be blank") String version,
            @NotBlank(message = "definition must not be blank") String definition) {}

    public record CloneTemplateRequest(
            @NotBlank(message = "newTemplateKey must not be blank") String newTemplateKey,
            String newName,
            String newVersion) {}

    public record ApproveRequest(
            @NotNull(message = "decision must not be null") Decision decision,
            String comment,
            String personaId) {}

    public record TransitionRequest(
            @NotBlank(message = "targetStage must not be blank") String targetStage,
            boolean force) {}

    public record StartWorkflowRequest(
            @NotBlank(message = "templateKey must not be blank") String templateKey) {}

    public record JiraSyncRequest(
            String ticketKey,
            @NotBlank(message = "status must not be blank") String status) {}
}
