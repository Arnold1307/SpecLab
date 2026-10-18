package de.acme.speclab.workflow.application;

import de.acme.speclab.integration.JiraStatusChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Feeds polled Jira status changes into the workflow engine; the engine decides what is allowed. */
@Component
public class JiraStatusListener {

    private final WorkflowJiraSyncService jiraSyncService;

    public JiraStatusListener(WorkflowJiraSyncService jiraSyncService) {
        this.jiraSyncService = jiraSyncService;
    }

    @EventListener
    public void on(JiraStatusChanged event) {
        jiraSyncService.syncFromJira(event.ticketKey(), event.statusName());
    }
}
