package de.acme.speclab.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.Role;
import de.acme.speclab.workflow.infrastructure.WorkflowPersonaRepository;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import tools.jackson.databind.json.JsonMapper;

// Personas (V2 seed): tom DEV, paul PO. Only DEV and PO map to approver roles (ApprovalService).
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class NotificationServiceTest {

    private static final String DEFINITION = """
        {"id":"notify-test","name":"Notify test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[]},
           {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
            "requiredApprovals":2,"timeout":172800,"notifications":["email","in-app"],
            "escalateAfterTimeout":true,"escalateTo":["role:manager"]}]}
        """;
    private static final Instant ENTERED = Instant.parse("2026-10-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-10-02T10:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @MockitoBean NotificationChannel emailChannel;

    @Autowired NotificationService notifications;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired TemplateService templateService;
    @Autowired ApplicationEvents publishedEvents;

    @Test
    void inAppNotificationIsWrittenAsEventWithoutChangingStage() {
        var instance = newInstance("proposal", ENTERED);

        int sent = notifications.notifyOnce(instance, stage("proposal"), NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW);

        assertThat(sent).isEqualTo(2);
        var inApp = notificationsOn(instance.getId(), "in-app");
        assertThat(inApp).hasSize(1);
        var row = inApp.get(0);
        assertThat(row.getEventType()).isEqualTo("NotificationSent");
        assertThat(row.getTriggeredBy()).isEqualTo(TriggeredBy.TIMEOUT);
        assertThat(row.getFromStage()).isEqualTo("proposal");
        assertThat(field(row, "recipient")).isEqualTo("paul");
        assertThat(field(row, "kind")).isEqualTo("WARNING");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).isEmpty();
    }

    @Test
    void emailGoesThroughChannelPortAndIsRecordedOnce() {
        var instance = newInstance("proposal", ENTERED);

        notifications.notifyOnce(instance, stage("proposal"), NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW);

        verify(emailChannel, times(1)).send(any(NotificationChannel.OutboundNotification.class));
        assertThat(notificationsOn(instance.getId(), "email")).hasSize(1);
    }

    @Test
    void sameKindForSameStageEntryIsNeverSentTwice() {
        var instance = newInstance("proposal", ENTERED);
        var stage = stage("proposal");
        notifications.notifyOnce(instance, stage, NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW);

        int second = notifications.notifyOnce(instance, stage, NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW.plusSeconds(3600));

        assertThat(second).isZero();
        assertThat(notificationEvents(instance.getId())).hasSize(2);
        verify(emailChannel, times(1)).send(any(NotificationChannel.OutboundNotification.class));
    }

    @Test
    void escalationIsNotDeduplicatedAgainstWarning() {
        var instance = newInstance("proposal", ENTERED);
        var stage = stage("proposal");
        notifications.notifyOnce(instance, stage, NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW);

        int escalated = notifications.notifyOnce(instance, stage, NotificationKind.ESCALATION,
                List.of("role:product-owner"), TriggeredBy.ESCALATION, NOW);

        assertThat(escalated).isEqualTo(2);
    }

    @Test
    void newStageEntryGetsItsOwnNotifications() {
        var instance = newInstance("proposal", ENTERED);
        var stage = stage("proposal");
        notifications.notifyOnce(instance, stage, NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW);
        var reentered = instances.save(new WorkflowInstance(instance.getId(), instance.getWorkItemId(),
                instance.getTemplateId(), "proposal", NOW, ENTERED, NOW));

        int again = notifications.notifyOnce(reentered, stage, NotificationKind.WARNING,
                List.of("role:product-owner"), TriggeredBy.TIMEOUT, NOW.plusSeconds(60));

        assertThat(again).isEqualTo(2);
    }

    @Test
    void unmappedRoleIsNotDeliveredAndNothingIsRecorded() {
        var instance = newInstance("proposal", ENTERED);

        int sent = notifications.notifyOnce(instance, stage("proposal"), NotificationKind.ESCALATION,
                List.of("role:manager"), TriggeredBy.ESCALATION, NOW);

        assertThat(sent).isZero();
        assertThat(notificationEvents(instance.getId())).isEmpty();
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()))
                .filteredOn(e -> "EscalationSkipped".equals(e.getEventType())).hasSize(1);
        verify(emailChannel, never()).send(any());
    }

    @Test
    void eventRowIsWrittenBeforeTheEmailIsSent() {
        var eventRepo = mock(WorkflowEventRepository.class);
        var personaRepo = mock(WorkflowPersonaRepository.class);
        var channel = mock(NotificationChannel.class);
        var paul = mock(Persona.class);
        when(paul.getId()).thenReturn("paul");
        when(personaRepo.findByRole(Role.PO)).thenReturn(List.of(paul));
        var service = new NotificationService(eventRepo, personaRepo, channel);
        var stage = stage("proposal");
        var instance = new WorkflowInstance(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "proposal", ENTERED, ENTERED, ENTERED);

        service.notifyOnce(instance, stage, NotificationKind.WARNING, List.of("role:product-owner"),
                TriggeredBy.TIMEOUT, NOW);

        var order = inOrder(eventRepo, channel);
        order.verify(eventRepo).save(argThat(e -> e.getDetails().contains("\"channel\":\"email\"")));
        order.verify(channel).send(any(NotificationChannel.OutboundNotification.class));
    }

    private List<WorkflowEvent> notificationEvents(UUID instanceId) {
        return events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId).stream()
                .filter(e -> "NotificationSent".equals(e.getEventType())).toList();
    }

    private List<WorkflowEvent> notificationsOn(UUID instanceId, String channel) {
        return notificationEvents(instanceId).stream()
                .filter(e -> channel.equals(field(e, "channel"))).toList();
    }

    private static String field(WorkflowEvent event, String name) {
        Map<?, ?> details = JSON.readValue(event.getDetails(), Map.class);
        return String.valueOf(details.get(name));
    }

    private WorkflowStage stage(String id) {
        return templateService.parse(DEFINITION).stages().stream()
                .filter(s -> s.getId().equals(id)).findFirst().orElseThrow();
    }

    private WorkflowInstance newInstance(String stage, Instant enteredAt) {
        String key = "notify-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Notify test", "1.0",
                DEFINITION, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Notify test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                enteredAt, enteredAt, enteredAt));
    }
}
