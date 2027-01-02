package de.acme.speclab.workflow.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.workflow.api.WorkflowDtos.*;
import de.acme.speclab.workflow.application.ApprovalService;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.application.WorkflowQueryService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.application.WorkflowViews.*;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
public class WorkflowController {

    private final WorkflowQueryService queryService;
    private final WorkflowService workflowService;
    private final ApprovalService approvalService;
    private final WorkflowJiraSyncService jiraSyncService;
    private final CurrentPersona currentPersona;
    private final WorkItemAccessService access;

    public WorkflowController(WorkflowQueryService queryService,
                              WorkflowService workflowService,
                              @Qualifier("workflowApprovalService") ApprovalService approvalService,
                              WorkflowJiraSyncService jiraSyncService,
                              CurrentPersona currentPersona,
                              WorkItemAccessService access) {
        this.queryService = queryService;
        this.workflowService = workflowService;
        this.approvalService = approvalService;
        this.jiraSyncService = jiraSyncService;
        this.currentPersona = currentPersona;
        this.access = access;
    }

    /** Feature-IDs, die die Person im Projekt sieht; ohne Projekt alle ihre Projekte. */
    private java.util.Set<UUID> visibleWorkItemIds(UUID projectId) {
        return access.visibleItems(projectId).stream().map(w -> w.id()).collect(java.util.stream.Collectors.toSet());
    }

    // Templates
    @GetMapping("/api/workflows/templates")
    public List<TemplateView> listTemplates() {
        return queryService.listTemplates();
    }

    @GetMapping("/api/workflows/templates/{templateId}")
    public TemplateView getTemplate(@PathVariable String templateId) {
        return queryService.getTemplate(templateId);
    }

    @PostMapping("/api/workflows/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateView createTemplate(@Valid @RequestBody CreateTemplateRequest req) {
        return queryService.createTemplate(req);
    }

    @PostMapping("/api/workflows/templates/{id}/clone")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateView cloneTemplate(@PathVariable String id, @Valid @RequestBody CloneTemplateRequest req) {
        return queryService.cloneTemplate(id, req);
    }

    // Feature / WorkItem Workflow Status
    @GetMapping({"/api/features/{featureId}/workflow", "/api/work-items/{featureId}/workflow"})
    public WorkflowStatusView getStatus(@PathVariable String featureId) {
        WorkflowInstance instance = readable(featureId);
        return queryService.getWorkflowStatus(instance);
    }

    // Start / assign workflow to feature
    @PostMapping({"/api/features/{featureId}/workflow", "/api/work-items/{featureId}/workflow"})
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowStatusView startWorkflow(@PathVariable String featureId,
                                            @Valid @RequestBody StartWorkflowRequest req) {
        UUID workItemId = queryService.resolveWorkItemId(featureId);
        mayChange(workItemId);
        return queryService.startWorkflow(workItemId, req.templateKey());
    }

    // Submit approval decision (API tokens prohibited)
    @PostMapping({"/api/features/{featureId}/workflow/approve", "/api/work-items/{featureId}/workflow/approve"})
    public WorkflowStatusView approve(@PathVariable String featureId, @Valid @RequestBody ApproveRequest req) {
        rejectApiToken("Workflow gates cannot be approved via API tokens.");
        WorkflowInstance instance = queryService.resolveInstance(featureId);
        access.read(instance.getWorkItemId());
        approvalService.recordApproval(instance.getId(), currentPersona.get().id(), req.decision(), req.comment());
        return queryService.getWorkflowStatus(instance);
    }

    // Manual stage transition
    @PostMapping({"/api/features/{featureId}/workflow/transition", "/api/work-items/{featureId}/workflow/transition"})
    public WorkflowStatusView transition(@PathVariable String featureId, @Valid @RequestBody TransitionRequest req) {
        WorkflowInstance instance = queryService.resolveInstance(featureId);
        mayChange(instance.getWorkItemId());
        if (req.force()) {
            mayOverrideGate(instance.getWorkItemId());
        }
        workflowService.transitionStage(instance.getId(), req.targetStage(), TriggeredBy.USER, req.force());
        return queryService.getWorkflowStatus(instance);
    }

    // Re-submit after rejection
    @PostMapping({"/api/features/{featureId}/workflow/resubmit", "/api/work-items/{featureId}/workflow/resubmit"})
    public WorkflowStatusView resubmit(@PathVariable String featureId) {
        WorkflowInstance instance = queryService.resolveInstance(featureId);
        mayChange(instance.getWorkItemId());
        workflowService.resubmit(instance.getId());
        return queryService.getWorkflowStatus(instance);
    }

    // Workflow Audit Trail
    @GetMapping({"/api/features/{featureId}/workflow/history", "/api/work-items/{featureId}/workflow/history"})
    public List<WorkflowEventView> getHistory(@PathVariable String featureId) {
        WorkflowInstance instance = readable(featureId);
        return queryService.getHistory(instance.getId());
    }

    // Approvals awaiting user
    @GetMapping("/api/workflows/approvals/pending")
    public List<PendingApprovalView> pendingApprovals(@RequestParam(required = false) UUID projectId) {
        return queryService.getPendingApprovals(currentPersona.get().id(), visibleWorkItemIds(projectId));
    }

    // Workflow board
    @GetMapping("/api/workflows/board")
    public WorkflowBoardView board(@RequestParam(defaultValue = "ALL") String filter,
                                   @RequestParam(required = false) UUID projectId) {
        return queryService.getBoard(filter, currentPersona.get().id(), visibleWorkItemIds(projectId));
    }

    // JIRA incoming status sync
    @PostMapping("/api/workflows/jira/sync")
    public Map<String, Object> syncFromJira(@Valid @RequestBody JiraSyncRequest request) {
        mayChange(access.read(request.ticketKey()).id());
        boolean transitioned = jiraSyncService.syncFromJira(request.ticketKey(), request.status());
        return Map.of(
                "ticketKey", request.ticketKey(),
                "status", request.status(),
                "transitioned", transitioned
        );
    }

    @PostMapping({"/api/features/{featureId}/workflow/jira-sync", "/api/work-items/{featureId}/workflow/jira-sync"})
    public Map<String, Object> syncFromJiraFeature(@PathVariable String featureId,
                                                  @Valid @RequestBody JiraSyncRequest request) {
        String key = request.ticketKey() != null && !request.ticketKey().isBlank()
                ? request.ticketKey()
                : featureId;
        mayChange(access.read(key).id());
        boolean transitioned = jiraSyncService.syncFromJira(key, request.status());
        return Map.of(
                "ticketKey", key,
                "status", request.status(),
                "transitioned", transitioned
        );
    }

    /** Ablauf lesen: Mitglied des Projekts; API-Tokens brauchen workflow:read. */
    private WorkflowInstance readable(String featureId) {
        WorkflowInstance instance = queryService.resolveInstance(featureId);
        access.read(instance.getWorkItemId());
        access.requireTokenScope("workflow:read");
        return instance;
    }

    /** Ablauf ändern: Projektrolle außer VIEWER; API-Tokens brauchen workflow:trigger. */
    private void mayChange(UUID workItemId) {
        access.contribute(workItemId);
        access.requireTokenScope("workflow:trigger");
    }

    /** Ein Gate überspringen (force) ersetzt Freigaben. Das dürfen nur Projekt- oder Org-Admins, nie API-Tokens. */
    private void mayOverrideGate(UUID workItemId) {
        rejectApiToken("Workflow gates cannot be overridden via API tokens.");
        access.require(workItemId, "PROJECT_ADMIN");
    }

    private static void rejectApiToken(String message) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_API_CLIENT".equals(a.getAuthority()))) {
            throw new AccessDeniedException(message);
        }
    }
}
