package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.events.WorkItemCreated;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class WorkItemCreatedWorkflowListener {
    private static final Logger log = LoggerFactory.getLogger(WorkItemCreatedWorkflowListener.class);

    private final WorkflowQueryService queryService;
    private final WorkflowInstanceRepository instanceRepository;
    private final WorkflowTemplateRepository templateRepository;

    public WorkItemCreatedWorkflowListener(
            WorkflowQueryService queryService,
            WorkflowInstanceRepository instanceRepository,
            WorkflowTemplateRepository templateRepository) {
        this.queryService = queryService;
        this.instanceRepository = instanceRepository;
        this.templateRepository = templateRepository;
    }

    @EventListener
    public void onWorkItemCreated(WorkItemCreated event) {
        if (instanceRepository.findByWorkItemId(event.workItemId()).isPresent()) {
            return;
        }

        String templateKey = "standard-approval";
        if ("SECURITY".equalsIgnoreCase(event.category())) {
            templateKey = "security-review";
        } else if ("BUGFIX".equalsIgnoreCase(event.category())) {
            templateKey = "fast-track";
        }

        if (!templateRepository.existsByTemplateKey(templateKey)) {
            templateKey = "standard-approval";
        }

        if (templateRepository.existsByTemplateKey(templateKey)) {
            try {
                queryService.startWorkflow(event.workItemId(), templateKey);
                log.info("Initialized workflow instance for workItem {} ({}) using template {}",
                        event.workItemId(), event.key(), templateKey);
            } catch (Exception e) {
                log.error("Failed to auto-start workflow for workItem {}: {}", event.workItemId(), e.getMessage(), e);
            }
        }
    }
}
