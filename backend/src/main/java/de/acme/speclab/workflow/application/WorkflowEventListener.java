package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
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

// Event-driven auto-transitions (spec 4.1, Appendix A). Source-side reading: a stage lists the event types
// that move the instance OUT of it in its autoTransitionOn array. On event E, if the CURRENT stage lists E,
// the instance advances to the next stage in template order. Forward-only holds by construction (index + 1).
// No stage id is hardcoded here, and the mapping lives on the template as data.
//
// Only events that exist in shared.events are wired. Listeners run AFTER_COMMIT, so they only react to
// committed source-module state. The current stage is read under the instance row lock, inside the
// transaction that performs the transition. Every transition goes through WorkflowService.transitionStage
// with TriggeredBy.EVENT, so gates, the jump rule and the rejection pause still apply. A refused transition
// is logged at INFO and does not fail anything. Other failures are logged at ERROR with the instance id.
//
// The workflow.auto-approve flag alone enables these transitions. workflow.enabled is not checked here (ruling).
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

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSpecApproved(SpecApproved event) {
        if (!autoApprove) {
            return;
        }
        autoTransition(event.workItemId(), "ApprovedByAll");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onChangesRequested(ChangesRequested event) {
        if (!autoApprove) {
            return;
        }
        autoTransition(event.workItemId(), ChangesRequested.class.getSimpleName());
    }

    private void autoTransition(UUID workItemId, String eventType) {
        UUID instanceId = null;
        try {
            instanceId = instances.findByWorkItemId(workItemId).map(WorkflowInstance::getId).orElse(null);
            if (instanceId == null) {
                return; // feature has no workflow yet
            }
            UUID id = instanceId;
            newTransaction.executeWithoutResult(status -> {
                if (SpecSubmitted.class.getSimpleName().equals(eventType) && workflow.isPausedForRejection(id)) {
                    workflow.resubmit(id);
                    return;
                }
                var instance = instances.findByIdForUpdate(id)
                        .orElseThrow(() -> new IllegalStateException("Workflow instance " + id + " vanished"));
                var stages = stagesOf(instance);
                int current = indexOf(stages, instance.getCurrentStage(), id);
                if (!listsEvent(stages.get(current), eventType)) {
                    return; // the current stage does not auto-transition on this event
                }
                if (current + 1 >= stages.size()) {
                    log.info("Auto-transition on {} skipped for workflow instance {}: stage '{}' is the last stage",
                            eventType, id, stages.get(current).getId());
                    return;
                }
                workflow.transitionStage(id, stages.get(current + 1).getId(), TriggeredBy.EVENT);
            });
        } catch (DomainRuleViolation refused) {
            log.info("Auto-transition on {} refused for workflow instance {} (work item {}): {}",
                    eventType, instanceLabel(instanceId), workItemId, refused.getMessage());
        } catch (RuntimeException failure) {
            log.error("Auto-transition on {} failed for workflow instance {} (work item {})",
                    eventType, instanceLabel(instanceId), workItemId, failure);
        }
    }

    private List<WorkflowStage> stagesOf(WorkflowInstance instance) {
        var template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template of instance " + instance.getId() + " is missing"));
        return templateService.parse(template.getDefinition()).stages();
    }

    private static boolean listsEvent(WorkflowStage stage, String eventType) {
        return stage.getAutoTransitionOn() != null && stage.getAutoTransitionOn().contains(eventType);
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

    // Log-safe label: the instance id is null when the failure happened before it was resolved.
    private static String instanceLabel(UUID instanceId) {
        return instanceId == null ? "(unresolved)" : instanceId.toString();
    }
}
