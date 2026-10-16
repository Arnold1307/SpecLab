package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Timeout checks for instances in stages with a timeout (spec 8.2). A warning is due 24h before the
// deadline, an escalation at the deadline (only when the stage sets escalateAfterTimeout). Both are
// sent at most once per stage entry, see NotificationService. Each instance is checked in its own
// transaction under the row lock, so a concurrent transition is serialised with the check.
@Service
public class WorkflowTimeoutService {

    static final Duration WARNING_LEAD = Duration.ofHours(24);

    private final Clock clock;
    private final WorkflowInstanceRepository instances;
    private final WorkflowTemplateRepository templates;
    private final TemplateService templateService;
    private final NotificationService notifications;
    private final TransactionTemplate transactions;

    public WorkflowTimeoutService(Clock clock, WorkflowInstanceRepository instances,
                                  WorkflowTemplateRepository templates, TemplateService templateService,
                                  NotificationService notifications, PlatformTransactionManager transactionManager) {
        this.clock = clock;
        this.instances = instances;
        this.templates = templates;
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
            transactions.executeWithoutResult(status -> checkInstance(id, now));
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
                    TriggeredBy.TIMEOUT, now);
        }
        if (stage.isEscalateAfterTimeout() && !now.isBefore(deadline)) {
            notifications.notifyOnce(instance, stage, NotificationKind.ESCALATION, nullToEmpty(stage.getEscalateTo()),
                    TriggeredBy.ESCALATION, now);
        }
    }

    private WorkflowStage currentStage(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        return templateService.parse(template.getDefinition()).stages().stream()
                .filter(stage -> stage.getId().equals(instance.getCurrentStage()))
                .findFirst().orElse(null);
    }

    private List<String> timedStageIds() {
        return templates.findAll().stream()
                .flatMap(template -> templateService.parse(template.getDefinition()).stages().stream())
                .filter(stage -> stage.getTimeout() != null)
                .map(WorkflowStage::getId)
                .distinct()
                .toList();
    }

    private static List<String> nullToEmpty(List<String> values) {
        return values == null ? List.of() : values;
    }
}
