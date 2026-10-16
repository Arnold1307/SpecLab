package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Explicit bean name: the approval module already registers a bean called "approvalService".
@Service("workflowApprovalService")
public class ApprovalService {

    private final WorkflowInstanceRepository instances;
    private final ApprovalDecisionRepository decisions;
    private final WorkflowTemplateRepository templates;
    private final TemplateService templateService;

    public ApprovalService(WorkflowInstanceRepository instances, ApprovalDecisionRepository decisions,
                           WorkflowTemplateRepository templates, TemplateService templateService) {
        this.instances = instances;
        this.decisions = decisions;
        this.templates = templates;
        this.templateService = templateService;
    }

    // Records one decision and returns the gate status after it. Lock, duplicate check, insert and
    // count run in one transaction under the instance's row lock, so two concurrent calls are
    // serialised: the second one sees the first decision both for the duplicate check and the count.
    @Transactional
    public ApprovalGateStatus recordApproval(UUID workflowInstanceId, String personaId, Decision decision,
                                             String comment) {
        WorkflowInstance instance = lock(workflowInstanceId);
        WorkflowStage stage = currentStage(instance);
        if (stage.getApprovers() == null || stage.getApprovers().isEmpty()) {
            throw new DomainRuleViolation("Stage '" + stage.getId() + "' has no approvers; nothing to approve");
        }
        Instant since = instance.getStageEnteredAt();
        if (decisions.existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
                workflowInstanceId, personaId, since)) {
            throw new DomainRuleViolation("Persona '" + personaId + "' has already decided on stage '"
                    + stage.getId() + "'");
        }
        Instant now = Instant.now();
        decisions.saveAndFlush(new ApprovalDecision(null, workflowInstanceId, personaId, decision, comment, now, now));
        return gateStatus(instance, stage);
    }

    // Reads the gate under the same row lock as recordApproval, so the count never reflects a
    // decision that is still being written by a concurrent transaction.
    @Transactional
    public ApprovalGateStatus checkApprovalGate(UUID workflowInstanceId) {
        WorkflowInstance instance = lock(workflowInstanceId);
        return gateStatus(instance, currentStage(instance));
    }

    private ApprovalGateStatus gateStatus(WorkflowInstance instance, WorkflowStage stage) {
        long approved = decisions.countByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
                instance.getId(), Decision.APPROVED, instance.getStageEnteredAt());
        return new ApprovalGateStatus(stage.getId(), stage.getRequiredApprovals(), approved);
    }

    private WorkflowInstance lock(UUID workflowInstanceId) {
        return instances.findByIdForUpdate(workflowInstanceId)
                .orElseThrow(() -> new NotFoundException("Workflow-Instanz nicht gefunden"));
    }

    private WorkflowStage currentStage(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        var definition = templateService.parse(template.getDefinition());
        return definition.stages().stream()
                .filter(stage -> stage.getId().equals(instance.getCurrentStage()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Stage '" + instance.getCurrentStage() + "' is not defined in template " + template.getTemplateKey()));
    }
}
