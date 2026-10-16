package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// Stage transitions of a workflow instance (spec §5.2, §8.1). Every state change writes one
// workflow_events row and publishes WorkflowStageChanged; refused transitions write nothing.
@Service
public class WorkflowService {

    static final String EVENT_STAGE_CHANGED = "StageChanged";
    static final String EVENT_GATE_OVERRIDDEN = "GateOverridden";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final WorkflowInstanceRepository instances;
    private final WorkflowEventRepository events;
    private final ApprovalDecisionRepository decisions;
    private final WorkflowTemplateRepository templates;
    private final TemplateService templateService;
    private final ApprovalService approvals;
    private final ApplicationEventPublisher publisher;

    public WorkflowService(WorkflowInstanceRepository instances, WorkflowEventRepository events,
                           ApprovalDecisionRepository decisions, WorkflowTemplateRepository templates,
                           TemplateService templateService, ApprovalService approvals,
                           ApplicationEventPublisher publisher) {
        this.instances = instances;
        this.events = events;
        this.decisions = decisions;
        this.templates = templates;
        this.templateService = templateService;
        this.approvals = approvals;
        this.publisher = publisher;
    }

    // Moves the instance to a stage of its template. A forward move out of a stage with approvers
    // requires the gate to be met. A backward move is not gated.
    @Transactional
    public void transitionStage(UUID workflowInstanceId, String targetStageId, TriggeredBy triggeredBy) {
        transitionStage(workflowInstanceId, targetStageId, triggeredBy, false);
    }

    // force = admin override of an unmet gate (spec §5.5). It is only valid for USER transitions and
    // writes a GateOverridden event instead of StageChanged when it actually overrides an unmet gate.
    // A forced transition also overrides a pause for rejection.
    @Transactional
    public void transitionStage(UUID workflowInstanceId, String targetStageId, TriggeredBy triggeredBy,
                                boolean force) {
        requireValues(targetStageId, triggeredBy);
        if (force && triggeredBy != TriggeredBy.USER) {
            throw new DomainRuleViolation("A gate override must be triggered by USER");
        }
        WorkflowInstance instance = lock(workflowInstanceId);
        if (!force && isPausedForRejection(instance)) {
            throw new DomainRuleViolation("Workflow is paused for rejection; re-submit or use an override");
        }
        move(instance, targetStageId, triggeredBy, force, false, null);
    }

    // Re-submit after a rejection (spec §8.1): re-enters the template's first stage with approvers as a
    // USER transition. Re-entering resets stage_entered_at, so earlier decisions fall out of scope.
    @Transactional
    public void resubmit(UUID workflowInstanceId) {
        WorkflowInstance instance = lock(workflowInstanceId);
        if (!isPausedForRejection(instance)) {
            throw new DomainRuleViolation("Workflow is not paused for rejection; nothing to re-submit");
        }
        var definition = definition(instance);
        String target = definition.stages().stream()
                .filter(stage -> stage.getApprovers() != null && !stage.getApprovers().isEmpty())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Template of instance " + instance.getId() + " has no stage with approvers to re-submit to"))
                .getId();
        move(instance, target, TriggeredBy.USER, false, true, Map.of("reason", "resubmit"));
    }

    // Derived, not stored (ruling): paused when the latest decision in the current stage is REJECTED.
    // A transition resets stage_entered_at, so decisions from earlier stage entries never count.
    @Transactional(readOnly = true)
    public boolean isPausedForRejection(UUID workflowInstanceId) {
        WorkflowInstance instance = instances.findById(workflowInstanceId)
                .orElseThrow(() -> new NotFoundException("Workflow-Instanz nicht gefunden"));
        return isPausedForRejection(instance);
    }

    private boolean isPausedForRejection(WorkflowInstance instance) {
        return decisions.findFirstByWorkflowInstanceIdAndDecidedAtGreaterThanEqualOrderByDecidedAtDesc(
                        instance.getId(), instance.getStageEnteredAt())
                .map(ApprovalDecision::getDecision)
                .map(decision -> decision == Decision.REJECTED)
                .orElse(false);
    }

    // Runs the gate check, state update, audit row and event publication for one locked instance.
    // Every refusal throws before anything is written, so a refused transition leaves no trace.
    private void move(WorkflowInstance instance, String targetStageId, TriggeredBy triggeredBy, boolean force,
                      boolean reentry, Map<String, Object> extraDetails) {
        var stages = definition(instance).stages();
        String fromStageId = instance.getCurrentStage();
        int from = indexOf(stages, fromStageId, instance);
        int to = indexOf(stages, targetStageId);
        if (from == to && !reentry) {
            throw new DomainRuleViolation("Workflow is already in stage '" + targetStageId + "'");
        }

        String eventType = EVENT_STAGE_CHANGED;
        Map<String, Object> details = extraDetails != null ? extraDetails : Map.of();
        if (to > from && hasApprovers(stages.get(from))) {
            var gate = approvals.checkApprovalGate(instance.getId());
            if (!gate.met()) {
                if (!force) {
                    throw new DomainRuleViolation("Gate of stage '" + fromStageId + "' not met: "
                            + gate.approvedCount() + " of " + gate.requiredApprovals() + " approvals");
                }
                eventType = EVENT_GATE_OVERRIDDEN;
                details = Map.of("gateStage", fromStageId,
                        "requiredApprovals", gate.requiredApprovals(),
                        "approvedCount", gate.approvedCount(),
                        "forced", true);
            }
        }

        Instant now = Instant.now();
        instance.setCurrentStage(targetStageId, now);
        instances.saveAndFlush(instance);
        events.save(new WorkflowEvent(null, instance.getId(), eventType, fromStageId, targetStageId,
                triggeredBy, toJson(details), now));
        publisher.publishEvent(new WorkflowStageChanged(instance.getId(), targetStageId));
    }

    private WorkflowInstance lock(UUID workflowInstanceId) {
        return instances.findByIdForUpdate(workflowInstanceId)
                .orElseThrow(() -> new NotFoundException("Workflow-Instanz nicht gefunden"));
    }

    private WorkflowTemplateDefinition definition(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        return templateService.parse(template.getDefinition());
    }

    private static int indexOf(List<WorkflowStage> stages, String stageId, WorkflowInstance instance) {
        int index = indexOf(stages, stageId);
        if (index < 0) {
            throw new IllegalStateException("Stage '" + stageId + "' is not defined in the template of instance "
                    + instance.getId());
        }
        return index;
    }

    private static int indexOf(List<WorkflowStage> stages, String stageId) {
        for (int i = 0; i < stages.size(); i++) {
            if (stages.get(i).getId().equals(stageId)) {
                return i;
            }
        }
        throw new DomainRuleViolation("Stage '" + stageId + "' does not exist in the template");
    }

    private static boolean hasApprovers(WorkflowStage stage) {
        return stage.getApprovers() != null && !stage.getApprovers().isEmpty();
    }

    private static void requireValues(String targetStageId, TriggeredBy triggeredBy) {
        if (targetStageId == null || targetStageId.isBlank()) {
            throw new DomainRuleViolation("Target stage must not be blank");
        }
        if (triggeredBy == null) {
            throw new DomainRuleViolation("Transition must name its trigger");
        }
    }

    private static String toJson(Map<String, Object> details) {
        return JSON.writeValueAsString(details);
    }
}
