package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.events.SpecSubmitted;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

// Flag ON (workflow.auto-approve=true). Runs against real PostgreSQL without a surrounding test
// transaction, so the AFTER_COMMIT listener fires as it does in production.
// management.tracing.enabled=false: ohne lokalen OTLP-Collector loggt der Exporter ERROR-Zeilen
// ("Failed to export spans"), die die Log-Assertions (doesNotContain("ERROR")) verfälschen. Dieser
// Test prüft keine Traces; TracingIntegrationTest bleibt mit Tracing aktiv.
@SpringBootTest(properties = {"workflow.auto-approve=true", "management.tracing.enabled=false"})
@Import(TestcontainersConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class WorkflowEventListenerTest {

    // Source-side reading (spec 4.1, Appendix A): draft lists SpecSubmitted, so SpecSubmitted moves draft to proposal.
    private static final String DRAFT_TO_PROPOSAL = """
        {"id":"event-test","name":"Event test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecSubmitted"]},
           {"id":"proposal","name":"Proposal","approvers":[],"autoTransitionOn":[]},
           {"id":"approved","name":"Approved","approvers":[],"autoTransitionOn":[]}]}
        """;

    // Fast-track shape (Appendix A): draft lists SpecSubmitted, next stage is an approval stage.
    private static final String FAST_TRACK = """
        {"id":"event-fast-track","name":"Event fast track","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecSubmitted"]},
           {"id":"approval","name":"Lead review","approvers":["role:lead-engineer"],"requiredApprovals":1,
            "autoTransitionOn":[]},
           {"id":"deploy","name":"Deploy","approvers":[],"autoTransitionOn":[]}]}
        """;

    // Gated source stage: review lists SpecSubmitted but needs one approval before it may advance.
    private static final String GATED_REVIEW = """
        {"id":"event-gated","name":"Event gated","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":[]},
           {"id":"review","name":"Review","approvers":["role:lead-engineer"],"requiredApprovals":1,
            "autoTransitionOn":["SpecSubmitted"]},
           {"id":"proposal","name":"Proposal","approvers":[],"autoTransitionOn":[]}]}
        """;

    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired WorkflowEventListener listener;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ApplicationEventPublisher publisher;

    @Test
    void shouldAutoTransitionToNextStageWhenCommittedSpecSubmittedAndSourceListsEvent() {
        var instance = newInstance(DRAFT_TO_PROPOSAL, "draft");

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                publisher.publishEvent(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID())));

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("StageChanged");
        assertThat(recorded.get(0).getFromStage()).isEqualTo("draft");
        assertThat(recorded.get(0).getToStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getTriggeredBy()).isEqualTo(WorkflowEvent.TriggeredBy.EVENT);
    }

    @Test
    void shouldAdvanceFastTrackDraftToApprovalOnSpecSubmitted() {
        var instance = newInstance(FAST_TRACK, "draft");

        listener.onSpecSubmitted(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID()));

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("approval");
    }

    // The discriminating check for AFTER_COMMIT: a plain @EventListener (which runs in the source
    // transaction) still commits its own REQUIRES_NEW transition and fails this test.
    @Test
    void shouldNotTransitionWhenSourceTransactionRollsBack() {
        var instance = newInstance(DRAFT_TO_PROPOSAL, "draft");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            publisher.publishEvent(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID()));
            status.setRollbackOnly();
        });

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("draft");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldLeaveInstanceUntouchedWhenCurrentStageDoesNotListSpecSubmitted() {
        var instance = newInstance(DRAFT_TO_PROPOSAL, "proposal");

        listener.onSpecSubmitted(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID()));

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldLogRefusedGateAtInfoAndNotThrow(CapturedOutput output) {
        var instance = newInstance(GATED_REVIEW, "review");

        listener.onSpecSubmitted(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID()));

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("review");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
        assertThat(output.getOut()).contains("INFO").contains(instance.getId().toString());
        // Nur die eigene Instanz prüfen: das Log ist ein gemeinsamer Strom (Exporter-Fehler anderer
        // Kontexte und der bewusste ERROR-Fall aus shouldLogUnexpectedFailure… können hineinfallen).
        assertThat(output.getOut()).doesNotContain("failed for workflow instance " + instance.getId());
    }

    @Test
    void shouldLogUnexpectedFailureAtErrorWithInstanceIdAndNotThrow(CapturedOutput output) {
        // Current stage is not defined in the template: the lookup fails with IllegalStateException.
        var instance = newInstance(DRAFT_TO_PROPOSAL, "retired-stage");

        listener.onSpecSubmitted(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID()));

        assertThat(output.getOut()).contains("ERROR").contains(instance.getId().toString());
        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("retired-stage");
    }

    @Test
    void shouldNoOpForFeatureWithoutWorkflowInstance(CapturedOutput output) {
        long eventsBefore = events.count();
        UUID workItemId = UUID.randomUUID();

        listener.onSpecSubmitted(new SpecSubmitted(workItemId, UUID.randomUUID()));

        // Kein Log zu diesem Work Item: ein fehlender Workflow ist ein No-op, kein Fehler.
        assertThat(output.getOut()).doesNotContain(workItemId.toString());
        assertThat(events.count()).isEqualTo(eventsBefore);
    }

    private WorkflowInstance newInstance(String definition, String stage) {
        String key = "event-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Event test", "1.0",
                definition, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Event test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                Instant.now().minusSeconds(60), Instant.now(), Instant.now()));
    }
}
