package de.acme.speclab.workflow;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.workflow.application.TemplateService;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// A failed outbound status write must leave a visible JIRA_SYNC_FAILED event, not only a log line.
@ExtendWith(MockitoExtension.class)
class JiraSyncFailureTest {

    private static final String TEMPLATE_JSON = """
        {"id":"standard","name":"Standard","version":"1","description":"test",
         "stages":[{"id":"review","name":"Review","syncJiraStatus":"In Review"}]}
        """;

    @Mock TicketSystem ticketSystem;
    @Mock WorkItems workItems;
    @Mock WorkflowInstanceRepository instances;
    @Mock WorkflowTemplateRepository templates;
    @Mock WorkflowService workflowService;
    @Mock WorkflowEventRepository events;

    @Test
    void failedJiraWriteIsRecordedInTheAuditTrail() {
        UUID workItemId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        Instant now = Instant.parse("2026-10-18T09:00:00Z");
        WorkflowInstance instance = new WorkflowInstance(null, workItemId, templateId, "review", now, now, now);
        when(templates.findById(templateId)).thenReturn(Optional.of(
            new WorkflowTemplate(templateId, "standard", "Standard", "1", TEMPLATE_JSON, now, now)));
        when(workItems.getById(workItemId)).thenReturn(new WorkItemView(workItemId, "PROJ-1", null, null, null,
            null, null, null, null, null, null, null, null, null, null));
        doThrow(new JiraUnavailableException("Jira antwortet mit HTTP 401", null))
            .when(ticketSystem).updateStatus("PROJ-1", "In Review");

        service().syncToJira(instance, "review");

        ArgumentCaptor<WorkflowEvent> saved = ArgumentCaptor.forClass(WorkflowEvent.class);
        verify(events).save(saved.capture());
        assertThat(saved.getValue().getEventType()).isEqualTo("JIRA_SYNC_FAILED");
        assertThat(saved.getValue().getWorkflowInstanceId()).isEqualTo(instance.getId());
        assertThat(saved.getValue().getDetails()).contains("PROJ-1", "In Review", "HTTP 401");
        verifyNoInteractions(workflowService);
    }

    @Test
    void failureDetailsNeverContainTheToken() {
        UUID workItemId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        Instant now = Instant.parse("2026-10-18T09:00:00Z");
        WorkflowInstance instance = new WorkflowInstance(null, workItemId, templateId, "review", now, now, now);
        when(templates.findById(templateId)).thenReturn(Optional.of(
            new WorkflowTemplate(templateId, "standard", "Standard", "1", TEMPLATE_JSON, now, now)));
        when(workItems.getById(workItemId)).thenReturn(new WorkItemView(workItemId, "PROJ-2", null, null, null,
            null, null, null, null, null, null, null, null, null, null));
        doThrow(new JiraUnavailableException("Jira ist nicht erreichbar", null))
            .when(ticketSystem).updateStatus(anyString(), anyString());

        service().syncToJira(instance, "review");

        ArgumentCaptor<WorkflowEvent> saved = ArgumentCaptor.forClass(WorkflowEvent.class);
        verify(events).save(saved.capture());
        assertThat(saved.getValue().getDetails()).doesNotContain("test-token");
    }

    private WorkflowJiraSyncService service() {
        return new WorkflowJiraSyncService(ticketSystem, workItems, instances, templates,
            new TemplateService("classpath:workflows/*.json"), workflowService, events,
            org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    }
}
