package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Runs against real PostgreSQL (Testcontainers) and without a surrounding test transaction:
// the concurrency tests need committed rows and separate database connections.
@SpringBootTest
@Import(TestcontainersConfig.class)
class ApprovalServiceTest {

    private static final String DEFINITION = """
        {"id":"approval-test","name":"Approval test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecGrilled"]},
           {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
            "requiredApprovals":2},
           {"id":"deploy","name":"Deploy","approvers":[],"requiredApprovals":0}]}
        """;

    @Autowired ApprovalService service;
    @Autowired ApprovalDecisionRepository decisions;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;

    @Test
    void shouldRecordApprovalAsDecision() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        service.recordApproval(instance.getId(), "lena", Decision.APPROVED, "Looks good");

        var recorded = decisions.findByWorkflowInstanceId(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getPersonaId()).isEqualTo("lena");
        assertThat(recorded.get(0).getDecision()).isEqualTo(Decision.APPROVED);
        assertThat(recorded.get(0).getComment()).isEqualTo("Looks good");
    }

    @Test
    void shouldRejectSecondDecisionByPersonaInSameStage() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null);

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "lena", Decision.REJECTED, "changed mind"))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(1);
    }

    @Test
    void shouldNotCountRejectedDecisionTowardGate() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var afterRejection = service.recordApproval(instance.getId(), "tom", Decision.REJECTED, "Not yet");
        assertThat(afterRejection.approvedCount()).isZero();
        assertThat(afterRejection.met()).isFalse();

        var afterApproval = service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null);
        assertThat(afterApproval.approvedCount()).isEqualTo(1);
        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(2);
    }

    @Test
    void shouldReportGateUnmetUntilRequiredApprovalsReached() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null);

        var unmet = service.checkApprovalGate(instance.getId());
        assertThat(unmet.stage()).isEqualTo("proposal");
        assertThat(unmet.requiredApprovals()).isEqualTo(2);
        assertThat(unmet.approvedCount()).isEqualTo(1);
        assertThat(unmet.met()).isFalse();

        var met = service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null);
        assertThat(met.approvedCount()).isEqualTo(2);
        assertThat(met.met()).isTrue();
    }

    @Test
    void shouldNotCountDecisionsMadeBeforeCurrentStageWasEntered() {
        var enteredAt = Instant.now().minusSeconds(60);
        var instance = newInstance("proposal", enteredAt);
        // Lena approved during an earlier pass through the template; that approval must not count.
        decisions.save(new ApprovalDecision(null, instance.getId(), "lena", Decision.APPROVED, null,
                enteredAt.minusSeconds(3600), enteredAt.minusSeconds(3600)));

        assertThat(service.checkApprovalGate(instance.getId()).approvedCount()).isZero();

        // Because the earlier decision is outside the current stage, lena may decide again now.
        var afterNewDecision = service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null);
        assertThat(afterNewDecision.approvedCount()).isEqualTo(1);
    }

    @Test
    void shouldReportGateMetForStageWithoutRequiredApprovals() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        var gate = service.checkApprovalGate(instance.getId());

        assertThat(gate.requiredApprovals()).isZero();
        assertThat(gate.met()).isTrue();
    }

    @Test
    void shouldRejectApprovalOnStageWithoutApprovers() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldFailForUnknownWorkflowInstance() {
        assertThatThrownBy(() -> service.checkApprovalGate(UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void shouldTakePessimisticWriteLockOnInstanceForGateAndRecording() throws NoSuchMethodException {
        var method = WorkflowInstanceRepository.class.getMethod("findByIdForUpdate", UUID.class);

        var lock = method.getAnnotation(Lock.class);
        assertThat(lock).as("findByIdForUpdate must carry @Lock").isNotNull();
        assertThat(lock.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(method.getAnnotation(Query.class)).as("explicit JPQL so the lock applies").isNotNull();
    }

    @Test
    void shouldAcceptOnlyOneOfTwoConcurrentDecisionsBySamePersona() throws Exception {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var outcomes = runConcurrently(
                () -> service.recordApproval(instance.getId(), "sara", Decision.APPROVED, "first"),
                () -> service.recordApproval(instance.getId(), "sara", Decision.APPROVED, "second"));

        assertThat(outcomes.stream().filter(o -> o == null).count()).isEqualTo(1);
        assertThat(outcomes.stream().filter(o -> o instanceof DomainRuleViolation).count()).isEqualTo(1);
        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(1);
    }

    @Test
    void shouldNotLoseUpdatesFromTwoConcurrentDistinctApprovals() throws Exception {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var outcomes = runConcurrently(
                () -> service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null),
                () -> service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null));

        assertThat(outcomes).containsOnlyNulls();
        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(2);
        // Serialised by the row lock: the second writer must observe the first approval, so the
        // gate is reported as met by at least one of the two calls.
        assertThat(service.checkApprovalGate(instance.getId()).approvedCount()).isEqualTo(2);
    }

    // Runs both tasks as close to simultaneously as possible; returns null on success or the thrown exception.
    private List<RuntimeException> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            List<Future<RuntimeException>> futures = new ArrayList<>();
            for (Runnable task : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        task.run();
                        return null;
                    } catch (RuntimeException e) {
                        return e;
                    }
                }));
            }
            start.countDown();
            var results = new ArrayList<RuntimeException>();
            for (Future<RuntimeException> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private WorkflowInstance newInstance(String stage, Instant enteredAt) {
        String key = "approval-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Approval test", "1.0",
                DEFINITION, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Approval test", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                enteredAt, enteredAt, enteredAt));
    }
}
