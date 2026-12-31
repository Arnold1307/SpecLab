package de.acme.speclab.workflow.application;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Explicit bean name: the approval module already registers a bean called "approvalService".
@Service("workflowApprovalService")
public class ApprovalService {

    // Retained for backward-compatibility with NotificationService
    static final Map<Role, String> APPROVER_ROLE_BY_PERSONA_ROLE = Map.of(
            Role.DEV, "role:lead-engineer",
            Role.PO, "role:product-owner",
            Role.REVIEWER, "role:reviewer");

    // ProjectRole -> stage approver role (spec 8.5 / Stufe 4 Welle 1, fail-closed).
    // Q-1: Gate 1 (standard-approval, proposal) verlangt role:reviewer und role:product-owner.
    static final Map<ProjectRole, String> APPROVER_ROLE_BY_PROJECT_ROLE = Map.of(
            ProjectRole.DEV, "role:lead-engineer",
            ProjectRole.PO, "role:product-owner",
            ProjectRole.REVIEWER, "role:reviewer");
    private static final Set<String> MAPPED_APPROVER_ROLES = Set.copyOf(APPROVER_ROLE_BY_PROJECT_ROLE.values());

    public static String approverRoleFor(Role personaRole) {
        if (personaRole == null) return null;
        return switch (personaRole) {
            case DEV -> "role:lead-engineer";
            case PO -> "role:product-owner";
            case REVIEWER -> "role:reviewer";
            default -> null;
        };
    }

    private final WorkflowInstanceRepository instances;
    private final ApprovalDecisionRepository decisions;
    private final WorkflowTemplateRepository templates;
    private final WorkflowPersonaRepository personas;
    private final TemplateService templateService;
    private final Specs specs;
    private final ApplicationEventPublisher events;
    private final WorkItems workItems;
    private final ProjectAccess projectAccess;

    public ApprovalService(WorkflowInstanceRepository instances, ApprovalDecisionRepository decisions,
                           WorkflowTemplateRepository templates, WorkflowPersonaRepository personas,
                           TemplateService templateService, Specs specs, ApplicationEventPublisher events,
                           WorkItems workItems, ProjectAccess projectAccess) {
        this.instances = instances;
        this.decisions = decisions;
        this.templates = templates;
        this.personas = personas;
        this.templateService = templateService;
        this.specs = specs;
        this.events = events;
        this.workItems = workItems;
        this.projectAccess = projectAccess;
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

        WorkItemView workItem = workItems.getById(instance.getWorkItemId());
        requireAssignedApprover(stage, persona, workItem.projectId());

        Instant since = instance.getStageEnteredAt();
        if (decisions.existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
                workflowInstanceId, personaId, since)) {
            throw new DomainRuleViolation("Persona '" + personaId + "' has already decided on stage '"
                    + stage.getId() + "'");
        }
        Optional<SpecSummary> specOpt = specs.latestFor(instance.getWorkItemId())
                .filter(s -> "IN_REVIEW".equals(s.status()));
        if (decision == Decision.APPROVED
                && specOpt.filter(spec -> personaId.equals(spec.createdBy())).isPresent()) {
            throw new DomainRuleViolation("Die Autorin oder der Autor darf die eigene Spec nicht freigeben.");
        }
        Instant now = Instant.now();
        decisions.saveAndFlush(new ApprovalDecision(null, workflowInstanceId, personaId, decision, comment, now, now));

        ApprovalGateStatus gate = gateStatus(instance, stage);

        if (decision == Decision.REJECTED && specOpt.isPresent()) {
            events.publishEvent(new ChangesRequested(
                    instance.getWorkItemId(), specOpt.get().id(), personaId, comment.trim()));
        } else if (decision == Decision.APPROVED && gate.met() && specOpt.isPresent()) {
            events.publishEvent(new SpecApproved(instance.getWorkItemId(), specOpt.get().id(), personaId));
        }

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    personaId,
                    ActorKind.USER,
                    workItem.projectId(),
                    "GATE_" + decision.name(),
                    "WORK_ITEM",
                    instance.getWorkItemId().toString(),
                    Map.of(
                            "stage", stage.getId(),
                            "decision", decision.name(),
                            "workflowInstanceId", instance.getId().toString(),
                            "effectiveRoles", projectAccess.getEffectiveRoles(workItem.projectId(), personaId, false)
                                    .stream().map(Enum::name).sorted().toList(),
                            "requiredRoles", stage.getApprovers(),
                            "gateMet", gate.met()
                    )
            ));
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
    // be one of them in the target project. An unmapped role or an unknown approver role is rejected.
    private void requireAssignedApprover(WorkflowStage stage, Persona persona, UUID projectId) {
        for (String approver : stage.getApprovers()) {
            if (!MAPPED_APPROVER_ROLES.contains(approver)) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "' requires " + approver
                        + ", which has no persona mapping yet");
            }
        }
        Set<ProjectRole> roles = (projectAccess != null && projectId != null)
                ? projectAccess.getEffectiveRoles(projectId, persona.getId(), false)
                : Set.of();

        boolean hasApprovedRole = roles.stream()
                .map(APPROVER_ROLE_BY_PROJECT_ROLE::get)
                .filter(Objects::nonNull)
                .anyMatch(stage.getApprovers()::contains);

        if (!hasApprovedRole) {
            throw new DomainRuleViolation("Persona '" + persona.getId() + "' (project roles " + roles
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
