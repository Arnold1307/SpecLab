package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class WorkflowTicketSyncListener {
    private static final Logger log = LoggerFactory.getLogger(WorkflowTicketSyncListener.class);

    private final WorkflowInstanceRepository instanceRepository;
    private final WorkflowJiraSyncService jiraSyncService;

    public WorkflowTicketSyncListener(
            WorkflowInstanceRepository instanceRepository,
            WorkflowJiraSyncService jiraSyncService) {
        this.instanceRepository = instanceRepository;
        this.jiraSyncService = jiraSyncService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onWorkflowStageChanged(WorkflowStageChanged event) {
        WorkflowInstance instance = instanceRepository.findById(event.workflowInstanceId()).orElse(null);
        if (instance == null) {
            log.warn("WorkflowInstance {} not found for ticket sync", event.workflowInstanceId());
            return;
        }

        jiraSyncService.syncToJira(instance, event.toStage());
    }
}
