package de.acme.speclab.workflow.application;

import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowPersonaRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Explicit bean name: the approval module already registers a bean called "approvalService".
@Service("workflowApprovalService")
public class ApprovalService {

    // Persona role -> stage approver role (spec 8.5, fail-closed). Known limit: role:manager and
    // role:cto have no persona mapping yet, so any stage naming them rejects every approval.
    static final Map<Role, String> APPROVER_ROLE_BY_PERSONA_ROLE = Map.of(
            Role.DEV, "role:lead-engineer",
            Role.PO, "role:product-owner");
    private static final Set<String> MAPPED_APPROVER_ROLES = Set.copyOf(APPROVER_ROLE_BY_PERSONA_ROLE.values());

    public static String approverRoleFor(Role personaRole) {
        return personaRole == null ? null : APPROVER_ROLE_BY_PERSONA_ROLE.get(personaRole);
    }

    private final WorkflowInstanceRepository instances;
    private final ApprovalDecisionRepository decisions;
    private final WorkflowTemplateRepository templates;
    private final WorkflowPersonaRepository personas;
    private final TemplateService templateService;
    private final Specs specs;
    private final ApplicationEventPublisher events;

    public ApprovalService(WorkflowInstanceRepository instances, ApprovalDecisionRepository decisions,
                           WorkflowTemplateRepository templates, WorkflowPersonaRepository personas,
                           TemplateService templateService, Specs specs, ApplicationEventPublisher events) {
        this.instances = instances;
        this.decisions = decisions;
        this.templates = templates;
        this.personas = personas;
        this.templateService = templateService;
        this.specs = specs;
        this.events = events;
    }

    // Records one decision and returns the gate status after it. Lock, membership check, duplicate
    // check, insert and count run in one transaction under the instance's row lock, so two concurrent
    // calls are serialised: the second one sees the first decision both for the duplicate check and the count.
    @Transactional
    public ApprovalGateStatus recordApproval(UUID workflowInstanceId, String personaId, Decision decision,
                                             String comment) {
        if (decision == null) {
            throw new DomainRuleViolation("Approval decision must not be null");
        }
        if (decision == Decision.REJECTED && (comment == null || comment.isBlank())) {
            throw new DomainRuleViolation("Bitte kurz beschreiben, was geändert werden soll.");
        }
        Persona persona = findPersona(personaId);
        WorkflowInstance instance = lock(workflowInstanceId);
        WorkflowStage stage = currentStage(instance);
        if (stage.getApprovers() == null || stage.getApprovers().isEmpty()) {
            throw new DomainRuleViolation("Stage '" + stage.getId() + "' has no approvers; nothing to approve");
        }
        requireAssignedApprover(stage, persona);
        Instant since = instance.getStageEnteredAt();
        if (decisions.existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
                workflowInstanceId, personaId, since)) {
            throw new DomainRuleViolation("Persona '" + personaId + "' has already decided on stage '"
                    + stage.getId() + "'");
        }
        Instant now = Instant.now();
        decisions.saveAndFlush(new ApprovalDecision(null, workflowInstanceId, personaId, decision, comment, now, now));

        ApprovalGateStatus gate = gateStatus(instance, stage);
        Optional<SpecSummary> specOpt = specs.latestFor(instance.getWorkItemId())
                .filter(s -> "IN_REVIEW".equals(s.status()));

        if (decision == Decision.REJECTED && specOpt.isPresent()) {
            events.publishEvent(new ChangesRequested(
                    instance.getWorkItemId(), specOpt.get().id(), personaId, comment.trim()));
        } else if (decision == Decision.APPROVED && gate.met() && specOpt.isPresent()) {
            events.publishEvent(new SpecApproved(instance.getWorkItemId(), specOpt.get().id()));
        }

        return gate;
    }

    // Reads the gate under the same row lock as recordApproval, so the count never reflects a
    // decision that is still being written by a concurrent transaction.
    @Transactional
    public ApprovalGateStatus checkApprovalGate(UUID workflowInstanceId) {
        WorkflowInstance instance = lock(workflowInstanceId);
        return gateStatus(instance, currentStage(instance));
    }

    // Fail-closed: every approver role of the stage must be mappable, and the persona's mapped role must
    // be one of them. An unmapped persona role or an unknown approver role is rejected.
    private static void requireAssignedApprover(WorkflowStage stage, Persona persona) {
        for (String approver : stage.getApprovers()) {
            if (!MAPPED_APPROVER_ROLES.contains(approver)) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "' requires " + approver
                        + ", which has no persona mapping yet");
            }
        }
        String mapped = persona.getRole() == null ? null : APPROVER_ROLE_BY_PERSONA_ROLE.get(persona.getRole());
        if (mapped == null || !stage.getApprovers().contains(mapped)) {
            throw new DomainRuleViolation("Persona '" + persona.getId() + "' (role " + persona.getRole()
                    + ") is not an assigned approver for stage '" + stage.getId() + "'");
        }
    }

    private Persona findPersona(String personaId) {
        if (personaId == null || personaId.isBlank()) {
            throw new DomainRuleViolation("Persona id must not be blank");
        }
        return personas.findById(personaId)
                .orElseThrow(() -> new DomainRuleViolation("Unknown persona '" + personaId + "'"));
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
