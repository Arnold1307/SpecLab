package de.acme.speclab.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Clock;
import java.time.Duration;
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

// Drives time through a mocked Clock. Personas (V2 seed): tom DEV, paul PO.
// Stage "proposal" has approvers lead-engineer (tom) and product-owner (paul), a 48h timeout,
// notifications in-app and email, and escalates to product-owner (paul).
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class WorkflowTimeoutServiceTest {

    private static final String DEFINITION = definition(true);
    private static final String NO_ESCALATION = definition(false);
    private static final Instant ENTERED = Instant.parse("2026-10-01T10:00:00Z");
    private static final Duration TIMEOUT = Duration.ofSeconds(172800);
    private static final Instant DEADLINE = ENTERED.plus(TIMEOUT);
    private static final Instant WARNING_AT = DEADLINE.minus(Duration.ofHours(24));
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @MockitoBean Clock clock;
    @MockitoBean NotificationChannel emailChannel;

    @Autowired WorkflowTimeoutService timeouts;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired ApplicationEvents publishedEvents;

    @Test
    void nothingIsSentOneSecondBeforeTheWarningThreshold() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);

        at(WARNING_AT.minusSeconds(1));
        timeouts.checkTimeouts();

        assertThat(notifications(instance.getId())).isEmpty();
    }

    @Test
    void warningIsSentExactlyTwentyFourHoursBeforeTheDeadline() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);

        at(WARNING_AT);
        timeouts.checkTimeouts();

        var sent = notifications(instance.getId());
        assertThat(sent).hasSize(4);
        assertThat(sent).allMatch(e -> e.getTriggeredBy() == TriggeredBy.TIMEOUT);
        assertThat(kinds(sent)).containsOnly("WARNING");
        assertThat(recipients(sent)).containsOnly("tom", "paul");
    }

    @Test
    void escalationIsSentAtTheDeadlineToTheEscalationTargetOnly() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);
        at(WARNING_AT);
        timeouts.checkTimeouts();

        at(DEADLINE);
        timeouts.checkTimeouts();

        var escalations = notifications(instance.getId()).stream()
                .filter(e -> e.getTriggeredBy() == TriggeredBy.ESCALATION).toList();
        assertThat(escalations).hasSize(2);
        assertThat(kinds(escalations)).containsOnly("ESCALATION");
        assertThat(recipients(escalations)).containsOnly("paul");
        assertThat(notifications(instance.getId())).hasSize(6);
    }

    @Test
    void repeatedTicksNeverSendTheSameNotificationTwice() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);

        for (Instant tick : List.of(WARNING_AT, WARNING_AT.plusSeconds(3600), DEADLINE,
                DEADLINE.plusSeconds(3600), DEADLINE.plus(Duration.ofDays(2)))) {
            at(tick);
            timeouts.checkTimeouts();
        }

        assertThat(notifications(instance.getId())).hasSize(6);
        assertThat(notifications(instance.getId()).stream().map(WorkflowEvent::getDetails).distinct()).hasSize(6);
        // Email port: 2 warnings (tom, paul) + 1 escalation (paul), each exactly once.
        verify(emailChannel, times(3)).send(any(NotificationChannel.OutboundNotification.class));
    }

    @Test
    void notificationsDoNotChangeTheStageOrPublishStageChanged() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);

        at(DEADLINE);
        timeouts.checkTimeouts();

        var reloaded = instances.findById(instance.getId()).orElseThrow();
        assertThat(reloaded.getCurrentStage()).isEqualTo("proposal");
        assertThat(reloaded.getStageEnteredAt()).isEqualTo(ENTERED);
        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).isEmpty();
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()))
                .allMatch(e -> "NotificationSent".equals(e.getEventType()));
    }

    @Test
    void stageWithoutTimeoutIsIgnored() {
        var instance = newInstance(DEFINITION, "draft", ENTERED);

        at(DEADLINE.plus(Duration.ofDays(30)));
        timeouts.checkTimeouts();

        assertThat(notifications(instance.getId())).isEmpty();
    }

    @Test
    void escalationIsSkippedWhenEscalateAfterTimeoutIsFalse() {
        var instance = newInstance(NO_ESCALATION, "proposal", ENTERED);

        at(DEADLINE.plusSeconds(3600));
        timeouts.checkTimeouts();

        assertThat(kinds(notifications(instance.getId()))).containsOnly("WARNING");
        assertThat(notifications(instance.getId())).hasSize(4);
    }

    @Test
    void reenteringTheStageStartsANewTimeoutCycle() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);
        at(DEADLINE);
        timeouts.checkTimeouts();
        assertThat(notifications(instance.getId())).hasSize(6);

        Instant reentered = DEADLINE.plus(Duration.ofDays(1));
        instances.save(new WorkflowInstance(instance.getId(), instance.getWorkItemId(), instance.getTemplateId(),
                "proposal", reentered, ENTERED, reentered));
        at(reentered.plus(TIMEOUT).minus(Duration.ofHours(24)));
        timeouts.checkTimeouts();

        assertThat(notifications(instance.getId())).hasSize(10);
    }

    private void at(Instant now) {
        when(clock.instant()).thenReturn(now);
    }

    private List<WorkflowEvent> notifications(UUID instanceId) {
        return events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId).stream()
                .filter(e -> "NotificationSent".equals(e.getEventType())).toList();
    }

    private static List<String> kinds(List<WorkflowEvent> rows) {
        return rows.stream().map(e -> field(e, "kind")).toList();
    }

    private static List<String> recipients(List<WorkflowEvent> rows) {
        return rows.stream().map(e -> field(e, "recipient")).distinct().toList();
    }

    private static String field(WorkflowEvent event, String name) {
        Map<?, ?> details = JSON.readValue(event.getDetails(), Map.class);
        return String.valueOf(details.get(name));
    }

    private WorkflowInstance newInstance(String definition, String stage, Instant enteredAt) {
        String key = "timeout-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Timeout test", "1.0",
                definition, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Timeout test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                enteredAt, enteredAt, enteredAt));
    }

    private static String definition(boolean escalate) {
        return """
            {"id":"timeout-test","name":"Timeout test","version":"1.0","description":"",
             "stages":[
               {"id":"draft","name":"Draft","approvers":[]},
               {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
                "requiredApprovals":2,"timeout":172800,"timeoutUnit":"seconds",
                "notifications":["email","in-app"],"escalateAfterTimeout":%s,
                "escalateTo":["role:product-owner"]}]}
            """.formatted(escalate);
    }
}
