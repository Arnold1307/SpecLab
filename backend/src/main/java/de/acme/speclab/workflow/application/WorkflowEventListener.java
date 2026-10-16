package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.events.SpecSubmitted;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

// Event-driven auto-transitions (spec 5.3, 2 decisions). A stage lists the event types that move the
// instance INTO it in its autoTransitionOn array (e.g. "proposal" lists "SpecSubmitted"). The mapping
// therefore lives on the template as data; nothing here names a stage.
//
// Only events that exist in shared.events are wired. Listeners run AFTER_COMMIT, so they only react to
// committed source-module state. Every transition goes through WorkflowService.transitionStage with
// TriggeredBy.EVENT, so gates, the jump rule and the rejection pause still apply. A refused transition is
// logged at INFO and does not fail anything. Other failures are logged at ERROR with the instance id.
@Component
public class WorkflowEventListener {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEventListener.class);

    private final WorkflowInstanceRepository instances;
    private final WorkflowTemplateRepository templates;
    private final TemplateService templateService;
    private final WorkflowService workflow;
    private final TransactionTemplate newTransaction;
    private final boolean autoApprove;

    public WorkflowEventListener(WorkflowInstanceRepository instances, WorkflowTemplateRepository templates,
                                 TemplateService templateService, WorkflowService workflow,
                                 PlatformTransactionManager transactionManager,
                                 @Value("${workflow.auto-approve:false}") boolean autoApprove) {
        this.instances = instances;
        this.templates = templates;
        this.templateService = templateService;
        this.workflow = workflow;
        // The source transaction has already committed when this runs, so the transition needs its own
        // transaction. A TransactionTemplate (not @Transactional) keeps a refused transition from marking a
        // shared transaction rollback-only, and lets the refusal be caught here.
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.autoApprove = autoApprove;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSpecSubmitted(SpecSubmitted event) {
        if (!autoApprove) {
            return;
        }
        autoTransition(event.workItemId(), SpecSubmitted.class.getSimpleName());
    }

    private void autoTransition(UUID workItemId, String eventType) {
        UUID instanceId = null;
        try {
            var instance = instances.findByWorkItemId(workItemId).orElse(null);
            if (instance == null) {
                return; // feature has no workflow yet
            }
            instanceId = instance.getId();
            var stages = stagesOf(instance);
            var targets = stages.stream()
                    .filter(stage -> stage.getAutoTransitionOn() != null
                            && stage.getAutoTransitionOn().contains(eventType))
                    .toList();
            if (targets.isEmpty()) {
                return; // template does not auto-transition on this event
            }
            if (targets.size() > 1) {
                log.error("Template of workflow instance {} lists {} on more than one stage; no auto-transition",
                        instanceId, eventType);
                return;
            }
            String target = targets.get(0).getId();
            if (indexOf(stages, target, instanceId) <= indexOf(stages, instance.getCurrentStage(), instanceId)) {
                log.info("Auto-transition on {} skipped for workflow instance {}: not a forward move to '{}'",
                        eventType, instanceId, target);
                return;
            }
            newTransaction.executeWithoutResult(status ->
                    workflow.transitionStage(instance.getId(), target, TriggeredBy.EVENT));
        } catch (DomainRuleViolation refused) {
            log.info("Auto-transition on {} refused for workflow instance {} (work item {}): {}",
                    eventType, instanceId, workItemId, refused.getMessage());
        } catch (RuntimeException failure) {
            log.error("Auto-transition on {} failed for workflow instance {} (work item {})",
                    eventType, instanceId, workItemId, failure);
        }
    }

    private List<WorkflowStage> stagesOf(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        return templateService.parse(template.getDefinition()).stages();
    }

    private static int indexOf(List<WorkflowStage> stages, String stageId, UUID instanceId) {
        for (int i = 0; i < stages.size(); i++) {
            if (stages.get(i).getId().equals(stageId)) {
                return i;
            }
        }
        throw new IllegalStateException("Stage '" + stageId + "' is not defined in the template of instance "
                + instanceId);
    }
}
