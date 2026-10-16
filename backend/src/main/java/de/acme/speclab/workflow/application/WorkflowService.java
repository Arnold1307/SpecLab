package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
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
import java.util.LinkedHashMap;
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
        boolean paused = isPausedForRejection(instance);
        if (paused && !force) {
            throw new DomainRuleViolation("Workflow is paused for rejection; re-submit or use an override");
        }
        move(instance, targetStageId, triggeredBy, force, false, paused, Map.of());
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
        move(instance, target, TriggeredBy.USER, false, true, false, Map.of("reason", "resubmit"));
        // The re-submit flag also exempts this move from the source-stage gate (ruling R6): a rejection
        // must always be able to send the instance back to the first gated stage.
    }

    // Derived, not stored: paused while any REJECTED decision exists in the current stage. Only a
    // re-entry clears it, because re-entry resets stage_entered_at and puts the rejection out of scope.
    // A later APPROVED from another persona does not clear it.
    @Transactional(readOnly = true)
    public boolean isPausedForRejection(UUID workflowInstanceId) {
        WorkflowInstance instance = instances.findById(workflowInstanceId)
                .orElseThrow(() -> new NotFoundException("Workflow-Instanz nicht gefunden"));
        return isPausedForRejection(instance);
    }

    private boolean isPausedForRejection(WorkflowInstance instance) {
        return decisions.existsByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
                instance.getId(), Decision.REJECTED, instance.getStageEnteredAt());
    }

    // Runs the checks, state update, audit row and event publication for one locked instance.
    // Every refusal throws before anything is written, so a refused transition leaves no trace.
    // Rules: leaving a stage with approvers needs its gate met; a forward move may only go to the next
    // stage; a forced move that overrides any of these (or a pause) writes GateOverridden.
    // resubmit = true marks a re-submit: same-stage re-entry is allowed and the source-stage gate is
    // skipped. Nothing else changes for it; the jump rule and the pause rule still apply to the caller.
    private void move(WorkflowInstance instance, String targetStageId, TriggeredBy triggeredBy, boolean force,
                      boolean resubmit, boolean pauseOverridden, Map<String, Object> extraDetails) {
        var stages = definition(instance).stages();
        String fromStageId = instance.getCurrentStage();
        int from = indexOf(stages, fromStageId, instance);
        int to = indexOf(stages, targetStageId);
        if (from == to && !resubmit) {
            throw new DomainRuleViolation("Workflow is already in stage '" + targetStageId + "'");
        }

        boolean jump = to > from + 1;
        if (jump && !force) {
            throw new DomainRuleViolation("Stage '" + fromStageId + "' may only advance to the next stage, not '"
                    + targetStageId + "'");
        }
        var details = new LinkedHashMap<String, Object>(extraDetails);
        boolean gateOverridden = false;
        if (from != to && !resubmit && hasApprovers(stages.get(from))) {
            var gate = approvals.checkApprovalGate(instance.getId());
            if (!gate.met()) {
                if (!force) {
                    throw new DomainRuleViolation("Gate of stage '" + fromStageId + "' not met: "
                            + gate.approvedCount() + " of " + gate.requiredApprovals() + " approvals");
                }
                gateOverridden = true;
                details.put("gateStage", fromStageId);
                details.put("requiredApprovals", gate.requiredApprovals());
                details.put("approvedCount", gate.approvedCount());
            }
        }
        if (jump) {
            details.put("skippedStages", stages.subList(from + 1, to).stream().map(WorkflowStage::getId).toList());
        }
        if (pauseOverridden) {
            details.put("pauseOverridden", true);
        }
        boolean overridden = force && (gateOverridden || jump || pauseOverridden);
        if (overridden) {
            details.put("forced", true);
        }

        Instant now = Instant.now();
        instance.setCurrentStage(targetStageId, now);
        instances.saveAndFlush(instance);
        events.save(new WorkflowEvent(null, instance.getId(),
                overridden ? EVENT_GATE_OVERRIDDEN : EVENT_STAGE_CHANGED,
                fromStageId, targetStageId, triggeredBy, toJson(details), now));
        publisher.publishEvent(new WorkflowStageChanged(instance.getId(), targetStageId, triggeredBy));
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
