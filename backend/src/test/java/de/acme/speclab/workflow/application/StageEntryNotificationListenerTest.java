package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Spec 7: entering a stage with notifications notifies its approvers, after commit. Runs against real
// PostgreSQL without a surrounding test transaction. Personas (V2 seed): tom DEV, paul PO.
// The feature.* imports are required: workflow_instances.work_item_id has an FK to work_item (V4), so a
// real work item row must exist. WorkflowServiceTest and WorkflowEventListenerTest seed data the same way.
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class StageEntryNotificationListenerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String PROPOSAL_TEMPLATE = """
        {"id":"notify-test","name":"Notify test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":[]},
           {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
            "requiredApprovals":2,"autoTransitionOn":[],"notifications":["email","in-app"]},
           {"id":"approved","name":"Approved","approvers":[],"autoTransitionOn":[]}]}
        """;

    private static final String QUIET_TEMPLATE = """
        {"id":"notify-quiet","name":"Notify quiet","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":[]},
           {"id":"quiet","name":"Quiet","approvers":[],"autoTransitionOn":[],"notifications":[]}]}
        """;

    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired WorkflowService service;
    @Autowired ApprovalService approvals;
    @Autowired StageEntryNotificationListener listener;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ApplicationEvents publishedEvents;

    @Test
    void shouldNotifyApproversOnceAfterSuccessfulEntryIntoStageWithNotifications() {
        var instance = newInstance(PROPOSAL_TEMPLATE, "draft");

        service.transitionStage(instance.getId(), "proposal", TriggeredBy.USER);

        var sent = notificationsFor(instance.getId());
        assertThat(sent).hasSize(4); // 2 personas (tom, paul) x 2 channels (email, in-app)
        assertThat(sent).allSatisfy(details -> assertThat(details.get("kind")).isEqualTo("STAGE_ENTERED"));
        assertThat(sent).extracting(details -> String.valueOf(details.get("recipient"))).containsOnly("tom", "paul");

        // Re-delivering the same stage-entry event does not send again.
        listener.on(new WorkflowStageChanged(instance.getId(), "proposal", TriggeredBy.USER));
        assertThat(notificationsFor(instance.getId())).hasSize(4);
    }

    // Discriminates the publish-before-check case: the refusal must happen before WorkflowStageChanged is
    // published, and no notification may exist. (With the listener removed this still passes, because a
    // refused move publishes nothing. The publish assertion is what catches a publish-before-gate bug.)
    @Test
    void shouldNotNotifyForRefusedTransition() {
        var instance = newInstance(PROPOSAL_TEMPLATE, "proposal");
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).isEmpty();
        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(notificationsFor(instance.getId())).isEmpty();
    }

    // AFTER_COMMIT discriminator: the transition is published inside the source transaction, which then rolls
    // back. Nothing may be notified. A listener that runs in the source transaction and commits its own
    // notification rows would leave NotificationSent rows behind and fail here.
    @Test
    void shouldNotNotifyWhenSourceTransactionRollsBack() {
        var instance = newInstance(PROPOSAL_TEMPLATE, "draft");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            service.transitionStage(instance.getId(), "proposal", TriggeredBy.USER);
            assertThat(publishedEvents.stream(WorkflowStageChanged.class)).hasSize(1);
            status.setRollbackOnly();
        });

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("draft");
        assertThat(notificationsFor(instance.getId())).isEmpty();
    }

    @Test
    void shouldNotNotifyWhenEnteredStageHasNoNotifications() {
        var instance = newInstance(QUIET_TEMPLATE, "draft");

        service.transitionStage(instance.getId(), "quiet", TriggeredBy.USER);

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("quiet");
        assertThat(notificationsFor(instance.getId())).isEmpty();
    }

    private List<Map<?, ?>> notificationsFor(UUID instanceId) {
        return events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId).stream()
                .filter(event -> "NotificationSent".equals(event.getEventType()))
                .map(StageEntryNotificationListenerTest::detailsOf)
                .toList();
    }

    private static Map<?, ?> detailsOf(WorkflowEvent event) {
        return JSON.readValue(event.getDetails(), Map.class);
    }

    private WorkflowInstance newInstance(String definition, String stage) {
        String key = "notify-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Notify test", "1.0",
                definition, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Notify test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                Instant.now().minusSeconds(60), Instant.now(), Instant.now()));
    }
}
