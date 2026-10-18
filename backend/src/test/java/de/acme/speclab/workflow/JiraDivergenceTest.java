package de.acme.speclab.workflow;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.application.TemplateService;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Inbound Jira status changes are forward-only. Anything the workflow may not take is recorded, never forced.
@ExtendWith(MockitoExtension.class)
class JiraDivergenceTest {

    // "review" and "approval" share one Jira status on purpose: a first-in-list pick would be a silent guess.
    private static final String TEMPLATE_JSON = """
        {"id":"standard","name":"Standard","version":"1","description":"test",
         "stages":[
           {"id":"draft","name":"Draft","syncJiraStatus":"Open"},
           {"id":"review","name":"Review","syncJiraStatus":"In Review"},
           {"id":"approval","name":"Approval","syncJiraStatus":"In Review"},
           {"id":"done","name":"Done","syncJiraStatus":"Done"}]}
        """;

    @Mock TicketSystem ticketSystem;
    @Mock WorkItems workItems;
    @Mock WorkflowInstanceRepository instances;
    @Mock WorkflowTemplateRepository templates;
    @Mock WorkflowService workflowService;
    @Mock WorkflowEventRepository events;

    private final UUID workItemId = UUID.randomUUID();
    private final UUID templateId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-10-18T09:00:00Z");
    private WorkflowInstance instance;

    @Test
    void unmappedJiraStatusIsRecordedAsDivergenceAndStageStaysPut() {
        givenInstanceInStage("draft");

        boolean moved = service().syncFromJira("PROJ-1", "Blocked");

        assertThat(moved).isFalse();
        WorkflowEvent recorded = onlyEvent();
        assertThat(recorded.getEventType()).isEqualTo("JIRA_DIVERGENCE");
        assertThat(recorded.getDetails()).contains("\"jiraStatus\":\"Blocked\"", "\"currentStage\":\"draft\"");
        verifyNoInteractions(workflowService);
    }

    @Test
    void ambiguousJiraStatusIsRecordedWithBothCandidates() {
        givenInstanceInStage("draft");

        boolean moved = service().syncFromJira("PROJ-1", "In Review");

        assertThat(moved).isFalse();
        WorkflowEvent recorded = onlyEvent();
        assertThat(recorded.getEventType()).isEqualTo("JIRA_DIVERGENCE");
        assertThat(recorded.getDetails()).contains("review", "approval");
        verifyNoInteractions(workflowService);
    }

    @Test
    void unambiguousJiraStatusMovesTheWorkflowAsBefore() {
        givenInstanceInStage("draft");

        boolean moved = service().syncFromJira("PROJ-1", "Done");

        assertThat(moved).isTrue();
        verify(workflowService).transitionStage(eq(instance.getId()), eq("done"), eq(TriggeredBy.EVENT), eq(false));
        verify(events, never()).save(any());
    }

    @Test
    void backwardJiraStatusIsRecordedAndNeverMovesTheWorkflowBack() {
        givenInstanceInStage("done");

        boolean moved = service().syncFromJira("PROJ-1", "Open");

        assertThat(moved).isFalse();
        assertThat(onlyEvent().getEventType()).isEqualTo("JIRA_DIVERGENCE");
        verify(workflowService, never()).transitionStage(any(), any(), any(), anyBoolean());
    }

    @Test
    void repeatedDivergenceIsNotRecordedAgainOnTheNextPoll() {
        givenInstanceInStage("draft");
        WorkflowEvent existing = new WorkflowEvent(null, instance.getId(), "JIRA_DIVERGENCE", "draft", null,
            TriggeredBy.EVENT, "{\"ticketKey\":\"PROJ-1\",\"jiraStatus\":\"Blocked\",\"currentStage\":\"draft\",\"candidateStages\":[]}",
            now);
        when(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).thenReturn(List.of(existing));

        service().syncFromJira("PROJ-1", "Blocked");

        verify(events, never()).save(any());
    }

    @Test
    void transitionTheEngineRejectsIsRecordedAsDivergenceInsteadOfFailingThePoll() {
        givenInstanceInStage("draft");
        doThrow(new DomainRuleViolation("Gate nicht erfüllt"))
            .when(workflowService).transitionStage(any(), eq("done"), any(), eq(false));

        boolean moved = service().syncFromJira("PROJ-1", "Done");

        assertThat(moved).isFalse();
        assertThat(onlyEvent().getEventType()).isEqualTo("JIRA_DIVERGENCE");
    }

    private void givenInstanceInStage(String stage) {
        instance = new WorkflowInstance(null, workItemId, templateId, stage, now, now, now);
        when(workItems.exists("PROJ-1")).thenReturn(true);
        when(workItems.get("PROJ-1")).thenReturn(new WorkItemView(workItemId, "PROJ-1", null, null, null,
            null, null, null, null, null, null, null, null, null, null));
        when(instances.findByWorkItemId(workItemId)).thenReturn(Optional.of(instance));
        when(templates.findById(templateId)).thenReturn(Optional.of(
            new WorkflowTemplate(templateId, "standard", "Standard", "1", TEMPLATE_JSON, now, now)));
    }

    private WorkflowEvent onlyEvent() {
        ArgumentCaptor<WorkflowEvent> saved = ArgumentCaptor.forClass(WorkflowEvent.class);
        verify(events).save(saved.capture());
        return saved.getValue();
    }

    private WorkflowJiraSyncService service() {
        return new WorkflowJiraSyncService(ticketSystem, workItems, instances, templates,
            new TemplateService("classpath:workflows/*.json"), workflowService, events,
            org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    }
}
