package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

// Spec 7: entering a stage notifies its approvers. Runs AFTER_COMMIT on WorkflowStageChanged, which
// WorkflowService publishes only for successful transitions. A refused transition therefore sends nothing.
// Sending is not a state change and does not bypass gates. Delivery de-duplication is per stage entry
// (NotificationService).
@Component
public class StageEntryNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(StageEntryNotificationListener.class);

    private final WorkflowInstanceRepository instances;
    private final WorkflowTemplateRepository templates;
    private final TemplateService templateService;
    private final NotificationService notifications;
    private final TransactionTemplate newTransaction;

    public StageEntryNotificationListener(WorkflowInstanceRepository instances, WorkflowTemplateRepository templates,
                                          TemplateService templateService, NotificationService notifications,
                                          PlatformTransactionManager transactionManager) {
        this.instances = instances;
        this.templates = templates;
        this.templateService = templateService;
        this.notifications = notifications;
        // Own transaction, as in WorkflowEventListener: the source transaction has already committed.
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(WorkflowStageChanged event) {
        UUID instanceId = event.workflowInstanceId();
        try {
            newTransaction.executeWithoutResult(status -> notifyEntry(event));
        } catch (RuntimeException failure) {
            log.error("Stage-entry notification failed for workflow instance {} (stage '{}')",
                    instanceId, event.toStage(), failure);
        }
    }

    private void notifyEntry(WorkflowStageChanged event) {
        WorkflowInstance instance = instances.findById(event.workflowInstanceId()).orElse(null);
        if (instance == null) {
            return;
        }
        if (!event.toStage().equals(instance.getCurrentStage())) {
            log.info("Stage-entry notification skipped for workflow instance {}: stage '{}' was already left",
                    instance.getId(), event.toStage());
            return;
        }
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        WorkflowStage stage = templateService.parse(template.getDefinition()).stages().stream()
                .filter(candidate -> candidate.getId().equals(event.toStage()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Stage '" + event.toStage()
                        + "' is not defined in the template of instance " + instance.getId()));
        notifications.notifyOnce(instance, stage, NotificationKind.STAGE_ENTERED, stage.getApprovers(),
                event.triggeredBy(), Instant.now());
    }
}
