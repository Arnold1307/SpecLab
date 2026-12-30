package de.acme.speclab.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStageChanged;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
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
// notifications in-app and email.
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class WorkflowTimeoutServiceTest {

    private static final String DEFINITION = definition(true, "role:product-owner", "\"timeoutUnit\":\"seconds\",");
    private static final String NO_ESCALATION = definition(false, "role:product-owner", "\"timeoutUnit\":\"seconds\",");
    private static final String NO_UNIT = definition(true, "role:product-owner", "");
    private static final String MANAGER = definition(true, "role:manager", "\"timeoutUnit\":\"seconds\",");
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
    @Autowired ApprovalDecisionRepository decisions;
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
    void omittedTimeoutUnitDefaultsToSeconds() {
        var instance = newInstance(NO_UNIT, "proposal", ENTERED);

        at(WARNING_AT.minusSeconds(1));
        timeouts.checkTimeouts();
        assertThat(notifications(instance.getId())).isEmpty();

        at(WARNING_AT);
        timeouts.checkTimeouts();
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

    @Test
    void unmappedEscalationTargetIsRecordedOnceAcrossTicks() {
        var instance = newInstance(MANAGER, "proposal", ENTERED);

        for (Instant tick : List.of(DEADLINE, DEADLINE.plusSeconds(3600), DEADLINE.plus(Duration.ofDays(1)))) {
            at(tick);
            timeouts.checkTimeouts();
        }

        var skipped = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()).stream()
                .filter(e -> "EscalationSkipped".equals(e.getEventType())).toList();
        assertThat(skipped).hasSize(1);
        assertThat(skipped.get(0).getTriggeredBy()).isEqualTo(TriggeredBy.ESCALATION);
        assertThat(field(skipped.get(0), "role")).isEqualTo("role:manager");
        assertThat(notifications(instance.getId()))
                .noneMatch(e -> e.getTriggeredBy() == TriggeredBy.ESCALATION);
    }

    @Test
    void warningsSkipApproversWhoAlreadyDecidedInThisStageEntry() {
        var instance = newInstance(DEFINITION, "proposal", ENTERED);
        decisions.saveAndFlush(new ApprovalDecision(null, instance.getId(), "tom", Decision.APPROVED, null,
                ENTERED.plusSeconds(3600), ENTERED.plusSeconds(3600)));

        at(WARNING_AT);
        timeouts.checkTimeouts();

        assertThat(recipients(notifications(instance.getId()))).containsOnly("paul");
        assertThat(notifications(instance.getId())).hasSize(2);
    }

    @Test
    void failingInstanceIsLoggedAndDoesNotStopTheOtherInstances() {
        var broken = newInstance(DEFINITION, "proposal", ENTERED);
        var healthy = newInstance(DEFINITION, "proposal", ENTERED);
        doThrow(new IllegalStateException("mail gateway down"))
                .when(emailChannel)
                .send(argThat(n -> n != null && n.body().contains(broken.getId().toString())));

        at(WARNING_AT);
        timeouts.checkTimeouts();

        assertThat(notifications(healthy.getId())).hasSize(4);
        assertThat(notifications(broken.getId())).isEmpty();
    }

    @Test
    void brokenTemplateDoesNotStopTheOtherInstances() {
        String key = "broken-" + UUID.randomUUID();
        templates.save(new WorkflowTemplate(null, key, "Broken", "1.0",
                "{\"id\":\"broken\",\"stages\":[{\"id\":\"bad-stage\",\"timeout\":5,\"timeoutUnit\":\"hours\"}]}",
                Instant.now(), Instant.now()));
        var healthy = newInstance(DEFINITION, "proposal", ENTERED);

        at(WARNING_AT);
        timeouts.checkTimeouts();

        assertThat(notifications(healthy.getId())).hasSize(4);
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

    private static String definition(boolean escalate, String escalateTo, String unitField) {
        return """
            {"id":"timeout-test","name":"Timeout test","version":"1.0","description":"",
             "stages":[
               {"id":"draft","name":"Draft","approvers":[]},
               {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
                "requiredApprovals":2,"timeout":172800,%s
                "notifications":["email","in-app"],"escalateAfterTimeout":%s,
                "escalateTo":["%s"]}]}
            """.formatted(unitField, escalate, escalateTo);
    }
}
