package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Timeout checks for instances in stages with a timeout (spec 8.2). A warning is due 24h before the
// deadline, an escalation at the deadline (only when the stage sets escalateAfterTimeout). Both are
// sent at most once per stage entry, see NotificationService. Timeouts are read in seconds only
// (TemplateService rejects any other timeoutUnit). Each instance is checked in its own transaction under
// the row lock, so a concurrent transition is serialised with the check. A failing template or instance
// is logged and skipped; it does not stop the rest of the tick.
@Service
public class WorkflowTimeoutService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowTimeoutService.class);
    static final Duration WARNING_LEAD = Duration.ofHours(24);

    private final Clock clock;
    private final WorkflowInstanceRepository instances;
    private final WorkflowTemplateRepository templates;
    private final ApprovalDecisionRepository decisions;
    private final TemplateService templateService;
    private final NotificationService notifications;
    private final TransactionTemplate transactions;

    public WorkflowTimeoutService(Clock clock, WorkflowInstanceRepository instances,
                                  WorkflowTemplateRepository templates, ApprovalDecisionRepository decisions,
                                  TemplateService templateService, NotificationService notifications,
                                  PlatformTransactionManager transactionManager) {
        this.clock = clock;
        this.instances = instances;
        this.templates = templates;
        this.decisions = decisions;
        this.templateService = templateService;
        this.notifications = notifications;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    // Never changes an instance's stage: it only sends notifications.
    public void checkTimeouts() {
        Instant now = clock.instant();
        List<String> timedStages = timedStageIds();
        if (timedStages.isEmpty()) {
            return;
        }
        List<UUID> candidates = instances.findByCurrentStageIn(timedStages).stream()
                .map(WorkflowInstance::getId).toList();
        for (UUID id : candidates) {
            try {
                transactions.executeWithoutResult(status -> checkInstance(id, now));
            } catch (RuntimeException e) {
                log.error("Timeout check failed for workflow instance {}; continuing with the other instances",
                        id, e);
            }
        }
    }

    private void checkInstance(UUID instanceId, Instant now) {
        WorkflowInstance instance = instances.findByIdForUpdate(instanceId).orElse(null);
        if (instance == null) {
            return;
        }
        WorkflowStage stage = currentStage(instance);
        if (stage == null || stage.getTimeout() == null) {
            return;
        }
        Instant deadline = instance.getStageEnteredAt().plusSeconds(stage.getTimeout());
        if (!now.isBefore(deadline.minus(WARNING_LEAD))) {
            notifications.notifyOnce(instance, stage, NotificationKind.WARNING, nullToEmpty(stage.getApprovers()),
                    decidedPersonaIds(instance), TriggeredBy.TIMEOUT, now);
        }
        if (stage.isEscalateAfterTimeout() && !now.isBefore(deadline)) {
            notifications.notifyOnce(instance, stage, NotificationKind.ESCALATION, nullToEmpty(stage.getEscalateTo()),
                    Set.of(), TriggeredBy.ESCALATION, now);
        }
    }

    // Approvers who already decided in the current stage entry do not need a reminder.
    private Set<String> decidedPersonaIds(WorkflowInstance instance) {
        Instant since = instance.getStageEnteredAt();
        return decisions.findByWorkflowInstanceId(instance.getId()).stream()
                .filter(decision -> !decision.getDecidedAt().isBefore(since))
                .map(ApprovalDecision::getPersonaId)
                .collect(Collectors.toUnmodifiableSet());
    }

    private WorkflowStage currentStage(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        return templateService.parse(template.getDefinition()).stages().stream()
                .filter(stage -> stage.getId().equals(instance.getCurrentStage()))
                .findFirst().orElse(null);
    }

    private List<String> timedStageIds() {
        var ids = new ArrayList<String>();
        for (WorkflowTemplate template : templates.findAll()) {
            try {
                templateService.parse(template.getDefinition()).stages().stream()
                        .filter(stage -> stage.getTimeout() != null)
                        .forEach(stage -> ids.add(stage.getId()));
            } catch (RuntimeException e) {
                log.error("Workflow template '{}' cannot be parsed; its timeouts are not checked",
                        template.getTemplateKey(), e);
            }
        }
        return ids.stream().distinct().toList();
    }

    private static List<String> nullToEmpty(List<String> values) {
        return values == null ? List.of() : values;
    }
}
