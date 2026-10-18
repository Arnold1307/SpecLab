package de.acme.speclab.workflow.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowJiraSyncTest {

    @Mock private TicketSystem ticketSystem;
    @Mock private WorkItems workItems;
    @Mock private WorkflowInstanceRepository instanceRepository;
    @Mock private WorkflowTemplateRepository templateRepository;
    @Mock private WorkflowService workflowService;
    @Mock private de.acme.speclab.workflow.infrastructure.WorkflowEventRepository eventRepository;

    private TemplateService templateService;
    private WorkflowJiraSyncService jiraSyncService;
    private WorkflowTicketSyncListener syncListener;

    private final UUID workItemId = UUID.randomUUID();
    private final UUID instanceId = UUID.randomUUID();
    private final UUID templateId = UUID.randomUUID();

    private final String definitionJson = """
            {
              "id": "standard-approval",
              "name": "Standard Approval",
              "version": "1.0",
              "stages": [
                { "id": "draft", "name": "Draft", "syncJiraStatus": "In Progress" },
                { "id": "proposal", "name": "Proposal Review", "syncJiraStatus": "In Review" },
                { "id": "approved", "name": "Approved", "syncJiraStatus": "Ready for Dev" },
                { "id": "deploy", "name": "Deploy", "syncJiraStatus": "Done" }
              ]
            }
            """;

    @BeforeEach
    void setUp() {
        templateService = new TemplateService("classpath:workflows/*.json");
        jiraSyncService = new WorkflowJiraSyncService(
                ticketSystem,
                workItems,
                instanceRepository,
                templateRepository,
                templateService,
                workflowService,
                eventRepository,
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)
        );
        syncListener = new WorkflowTicketSyncListener(instanceRepository, jiraSyncService);
    }

    @Test
    void syncsTicketStatusToJiraWhenStageHasSyncStatus() {
        WorkflowInstance instance = new WorkflowInstance(instanceId, workItemId, templateId, "proposal", Instant.now(), Instant.now(), Instant.now());
        WorkflowTemplate template = new WorkflowTemplate(templateId, "standard-approval", "Standard Approval", "1.0", definitionJson, Instant.now(), Instant.now());
        WorkItemView workItem = new WorkItemView(
                workItemId, "PROJ-347", "FEATURE", "PAYMENT", "HIGH", "Payment Retry",
                "Description", "payment-retry", Stage.DRAFT, "Hint", "To Do", "JIRA",
                "lena", Instant.now(), Instant.now()
        );

        when(instanceRepository.findById(instanceId)).thenReturn(Optional.of(instance));
        when(templateRepository.findById(templateId)).thenReturn(Optional.of(template));
        when(workItems.getById(workItemId)).thenReturn(workItem);

        syncListener.onWorkflowStageChanged(new WorkflowStageChanged(instanceId, "proposal", TriggeredBy.USER));

        verify(ticketSystem).updateStatus("PROJ-347", "In Review");
    }

    @Test
    void incomingJiraSyncFindsMatchingStageAndTransitions() {
        WorkflowInstance instance = new WorkflowInstance(instanceId, workItemId, templateId, "draft", Instant.now(), Instant.now(), Instant.now());
        WorkflowTemplate template = new WorkflowTemplate(templateId, "standard-approval", "Standard Approval", "1.0", definitionJson, Instant.now(), Instant.now());
        WorkItemView workItem = new WorkItemView(
                workItemId, "PROJ-347", "FEATURE", "PAYMENT", "HIGH", "Payment Retry",
                "Description", "payment-retry", Stage.DRAFT, "Hint", "To Do", "JIRA",
                "lena", Instant.now(), Instant.now()
        );

        when(workItems.exists("PROJ-347")).thenReturn(true);
        when(workItems.get("PROJ-347")).thenReturn(workItem);
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.of(instance));
        when(templateRepository.findById(templateId)).thenReturn(Optional.of(template));

        boolean transitioned = jiraSyncService.syncFromJira("PROJ-347", "In Review");

        assertThat(transitioned).isTrue();
        verify(workflowService).transitionStage(instanceId, "proposal", TriggeredBy.EVENT, false);
    }

    @Test
    void incomingJiraSyncNoOpIfAlreadyInTargetStage() {
        WorkflowInstance instance = new WorkflowInstance(instanceId, workItemId, templateId, "proposal", Instant.now(), Instant.now(), Instant.now());
        WorkflowTemplate template = new WorkflowTemplate(templateId, "standard-approval", "Standard Approval", "1.0", definitionJson, Instant.now(), Instant.now());
        WorkItemView workItem = new WorkItemView(
                workItemId, "PROJ-347", "FEATURE", "PAYMENT", "HIGH", "Payment Retry",
                "Description", "payment-retry", Stage.DRAFT, "Hint", "To Do", "JIRA",
                "lena", Instant.now(), Instant.now()
        );

        when(workItems.exists("PROJ-347")).thenReturn(true);
        when(workItems.get("PROJ-347")).thenReturn(workItem);
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.of(instance));
        when(templateRepository.findById(templateId)).thenReturn(Optional.of(template));

        boolean transitioned = jiraSyncService.syncFromJira("PROJ-347", "In Review");

        assertThat(transitioned).isFalse();
        verifyNoInteractions(workflowService);
    }
}
