package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Runs against real PostgreSQL (Testcontainers) without a surrounding test transaction, so that
// every service call commits or rolls back on its own, as it does in production.
// Personas (V2 seed): tom DEV, paul PO, lena RE, sara QA. Only DEV and PO map to approver roles.
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class WorkflowServiceTest {

    private static final String DEFINITION = """
        {"id":"workflow-test","name":"Workflow test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecGrilled"]},
           {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
            "requiredApprovals":2},
           {"id":"approved","name":"Approved","approvers":[],"autoTransitionOn":["ApprovedByAll"]},
           {"id":"signoff","name":"Sign-off","approvers":["role:product-owner"],"requiredApprovals":1},
           {"id":"deploy","name":"Deploy","approvers":[],"autoTransitionOn":["DeploymentTriggered"]}]}
        """;

    @Autowired WorkflowService service;
    @Autowired ApprovalService approvals;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired ApprovalDecisionRepository decisions;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired ApplicationEvents publishedEvents;

    @Test
    void shouldMoveToKnownStageSettingStageEnteredAtAndWritingEvent() {
        var before = Instant.now();
        var instance = newInstance("draft", before.minusSeconds(3600));

        service.transitionStage(instance.getId(), "proposal", TriggeredBy.USER);

        var reloaded = instances.findById(instance.getId()).orElseThrow();
        assertThat(reloaded.getCurrentStage()).isEqualTo("proposal");
        assertThat(reloaded.getStageEnteredAt()).isAfterOrEqualTo(before);
        assertThat(reloaded.getUpdatedAt()).isAfterOrEqualTo(before);

        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("StageChanged");
        assertThat(recorded.get(0).getFromStage()).isEqualTo("draft");
        assertThat(recorded.get(0).getToStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getTriggeredBy()).isEqualTo(TriggeredBy.USER);
        assertThat(recorded.get(0).getDetails()).isNotNull();
    }

    @Test
    void shouldRejectTransitionToStageNotInTemplateWithoutEvent() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "nowhere", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("nowhere");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("draft");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldRefuseForwardTransitionOutOfGatedStageWhileGateUnmet() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        int eventsBefore = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()).size();

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("proposal");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).hasSize(eventsBefore);
        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).isEmpty();
    }

    @Test
    void shouldAllowForwardTransitionWhenGateMetAndPublishEvent() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        approvals.recordApproval(instance.getId(), "paul", Decision.APPROVED, null);

        service.transitionStage(instance.getId(), "approved", TriggeredBy.USER);

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("approved");
        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).extracting(WorkflowEvent::getEventType).containsExactly("StageChanged");
        assertThat(publishedEvents.stream(WorkflowStageChanged.class))
                .containsExactly(new WorkflowStageChanged(instance.getId(), "approved", TriggeredBy.USER));
    }

    @Test
    void shouldWriteGateOverriddenEventWhenForcingPastUnmetGate() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);

        service.transitionStage(instance.getId(), "approved", TriggeredBy.USER, true);

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("approved");
        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("GateOverridden");
        assertThat(recorded.get(0).getFromStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getToStage()).isEqualTo("approved");
        assertThat(recorded.get(0).getTriggeredBy()).isEqualTo(TriggeredBy.USER);
        assertThat(recorded.get(0).getDetails()).contains("\"approvedCount\": 1").contains("\"requiredApprovals\": 2");
        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).hasSize(1);
    }

    @Test
    void shouldRefuseForcedTransitionUnlessTriggeredByUser() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.EVENT, true))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldNotPauseWithoutRejectedDecisionInCurrentStage() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThat(service.isPausedForRejection(instance.getId())).isFalse();
    }

    @Test
    void shouldPauseWhenLatestDecisionInStageIsRejected() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Scope unclear");

        assertThat(service.isPausedForRejection(instance.getId())).isTrue();
    }

    @Test
    void shouldKeepPauseWhenRejectionIsFollowedByLaterApproval() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Not yet");
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);

        assertThat(service.isPausedForRejection(instance.getId())).isTrue();
    }

    @Test
    void shouldClearPauseOnlyThroughResubmitAfterRejection() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(600));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Not yet");
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        assertThat(service.isPausedForRejection(instance.getId())).isTrue();

        service.resubmit(instance.getId());

        assertThat(service.isPausedForRejection(instance.getId())).isFalse();
    }

    @Test
    void shouldRefuseForwardTransitionWhilePausedForRejection() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Not yet");

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("paused");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
    }

    @Test
    void shouldWriteGateOverriddenWithPauseOverriddenWhenForcedMoveOverridesPause() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Not yet");

        service.transitionStage(instance.getId(), "approved", TriggeredBy.USER, true);

        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("GateOverridden");
        assertThat(recorded.get(0).getDetails()).contains("\"pauseOverridden\": true");
    }

    @Test
    void shouldRefuseJumpOverGatedStageWithoutForce() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("next stage");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("draft");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
        assertThat(publishedEvents.stream(WorkflowStageChanged.class)).isEmpty();
    }

    @Test
    void shouldWriteGateOverriddenForForcedJumpOverGatedStage() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        service.transitionStage(instance.getId(), "approved", TriggeredBy.USER, true);

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("approved");
        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("GateOverridden");
        assertThat(recorded.get(0).getDetails()).contains("\"proposal\"");
    }

    @Test
    void shouldRefuseBackwardMoveOutOfGatedStageWhileGateUnmet() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "draft", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("proposal");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldLetOnlyOneOfTwoConcurrentTransitionsFromSameStageSucceed() throws Exception {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        approvals.recordApproval(instance.getId(), "paul", Decision.APPROVED, null);

        // Each call reports its own refusal as a value so both outcomes can be asserted.
        var outcomes = runConcurrently(
                () -> attempt(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER)),
                () -> attempt(() -> service.transitionStage(instance.getId(), "approved", TriggeredBy.USER)));

        assertThat(outcomes.stream().filter(Success.class::isInstance)).hasSize(1);
        assertThat(outcomes.stream().filter(DomainRuleViolation.class::isInstance)).hasSize(1);
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).hasSize(1);
    }

    private record Success() {}

    private static List<Object> runConcurrently(Callable<Object> first, Callable<Object> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            var results = new ArrayList<Object>();
            for (Future<Object> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static Object attempt(Runnable call) {
        try {
            call.run();
            return new Success();
        } catch (DomainRuleViolation e) {
            return e;
        }
    }

    @Test
    void shouldRefuseOrdinaryTransitionWhilePausedForRejection() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Scope unclear");
        int eventsBefore = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()).size();

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "draft", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("paused");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).hasSize(eventsBefore);
    }

    @Test
    void shouldResubmitToFirstProposalStageAsUserTransitionAndClearPause() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(600));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Scope unclear");
        var rejectedAt = decisions.findByWorkflowInstanceId(instance.getId()).get(0).getDecidedAt();

        service.resubmit(instance.getId());

        var reloaded = instances.findById(instance.getId()).orElseThrow();
        assertThat(reloaded.getCurrentStage()).isEqualTo("proposal");
        assertThat(reloaded.getStageEnteredAt()).isAfter(rejectedAt);
        assertThat(service.isPausedForRejection(instance.getId())).isFalse();
        assertThat(approvals.checkApprovalGate(instance.getId()).approvedCount()).isZero();

        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("StageChanged");
        assertThat(recorded.get(0).getFromStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getToStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getTriggeredBy()).isEqualTo(TriggeredBy.USER);
    }

    @Test
    void shouldRefuseResubmitWhenNotPausedForRejection() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.resubmit(instance.getId()))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldResubmitFromLaterGatedStageWithUnmetGateToFirstGatedStage() {
        var instance = newInstance("signoff", Instant.now().minusSeconds(600));
        approvals.recordApproval(instance.getId(), "paul", Decision.REJECTED, "Not yet");
        assertThat(service.isPausedForRejection(instance.getId())).isTrue();

        service.resubmit(instance.getId());

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("proposal");
        assertThat(service.isPausedForRejection(instance.getId())).isFalse();
        var recorded = events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getEventType()).isEqualTo("StageChanged");
        assertThat(recorded.get(0).getFromStage()).isEqualTo("signoff");
        assertThat(recorded.get(0).getToStage()).isEqualTo("proposal");
        assertThat(recorded.get(0).getTriggeredBy()).isEqualTo(TriggeredBy.USER);
        assertThat(recorded.get(0).getDetails()).contains("\"reason\": \"resubmit\"");
    }

    @Test
    void shouldRefuseBackwardMoveOutOfGatedStageWithUnmetGateWhenNotResubmit() {
        var instance = newInstance("signoff", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.transitionStage(instance.getId(), "proposal", TriggeredBy.USER))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("signoff");

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("signoff");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    @Test
    void shouldFailForUnknownWorkflowInstance() {
        assertThatThrownBy(() -> service.transitionStage(UUID.randomUUID(), "approved", TriggeredBy.USER))
                .isInstanceOf(NotFoundException.class);
    }

    private WorkflowInstance newInstance(String stage, Instant enteredAt) {
        String key = "workflow-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Workflow test", "1.0",
                DEFINITION, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Workflow test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                enteredAt, enteredAt, enteredAt));
    }
}
