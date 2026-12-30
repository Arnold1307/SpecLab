package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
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
import java.util.Set;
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
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Runs against real PostgreSQL (Testcontainers) and without a surrounding test transaction:
// the concurrency tests need committed rows and separate database connections.
// Personas (V2 seed): lena RE, tom DEV, sara QA, paul PO. Only DEV and PO map to approver roles.
@SpringBootTest
@Import(TestcontainersConfig.class)
class ApprovalServiceTest {

    private static final String DEFINITION = """
        {"id":"approval-test","name":"Approval test","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecGrilled"]},
           {"id":"proposal","name":"Proposal","approvers":["role:lead-engineer","role:product-owner"],
            "requiredApprovals":2},
           {"id":"po-only","name":"PO only","approvers":["role:product-owner"],"requiredApprovals":1},
           {"id":"manager-gate","name":"Manager","approvers":["role:manager"],"requiredApprovals":1},
           {"id":"deploy","name":"Deploy","approvers":[],"requiredApprovals":0}]}
        """;

    @Autowired ApprovalService service;
    @Autowired ApprovalDecisionRepository decisions;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMembershipRepository memberships;

    @Test
    void shouldRecordApprovalAsDecision() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        service.recordApproval(instance.getId(), "tom", Decision.APPROVED, "Looks good");

        var recorded = decisions.findByWorkflowInstanceId(instance.getId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getPersonaId()).isEqualTo("tom");
        assertThat(recorded.get(0).getDecision()).isEqualTo(Decision.APPROVED);
        assertThat(recorded.get(0).getComment()).isEqualTo("Looks good");
    }

    @Test
    void shouldAcceptMappedPersonaWhoseRoleIsListedAsApprover() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var gate = service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null);

        assertThat(gate.approvedCount()).isEqualTo(1);
    }

    @Test
    void shouldRejectMappedPersonaWhoseRoleIsNotListedAsApprover() {
        var instance = newInstance("po-only", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("tom");

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldRejectPersonaWithUnmappedRoleFailClosed() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        // lena is RE and sara is QA; neither has a mapping to an approver role.
        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "lena", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("lena");
        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "sara", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("sara");

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldRejectStageRequiringUnmappedApproverRoleNamingTheRole() {
        var instance = newInstance("manager-gate", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("role:manager");
        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("role:manager");

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldRejectApprovalWhenPersonaLacksRoleInTargetProject() {
        Project projB = projects.saveAndFlush(new Project("PROJB", "Project B", null, "standard-approval"));
        // Paul is PO in DEFAULT project, but in Project B he only has VIEWER role
        memberships.saveAndFlush(new ProjectMembership(projB.getId(), "paul", Set.of(ProjectRole.VIEWER), "MANUAL"));

        var instance = newInstance("po-only", Instant.now().minusSeconds(60), projB.getId());

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("paul")
                .hasMessageContaining("VIEWER");

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldRejectUnknownPersonaWithDomainError() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "nobody", Decision.APPROVED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("nobody");
    }

    @Test
    void shouldRejectNullDecisionWithDomainError() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", null, null))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldRejectSecondDecisionByPersonaInSameStage() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));
        service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.REJECTED, "changed mind"))
                .isInstanceOf(DomainRuleViolation.class);

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(1);
    }

    @Test
    void shouldNotCountRejectedDecisionTowardGate() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var afterRejection = service.recordApproval(instance.getId(), "tom", Decision.REJECTED, "Not yet");

        assertThat(afterRejection.approvedCount()).isZero();
        assertThat(afterRejection.met()).isFalse();
    }

    @Test
    void shouldRequireCommentWhenRejecting() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.REJECTED, null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Bitte kurz beschreiben");
        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.REJECTED, "   "))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Bitte kurz beschreiben");

        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).isEmpty();
    }

    @Test
    void shouldIgnoreDecisionsFromPreviousStageStay() {
        var enteredAt = Instant.now().minusSeconds(60);
        var instance = newInstance("proposal", enteredAt);

        // A decision recorded before the current stage stay (simulating a loop back to proposal)
        // must not count toward the gate.
        decisions.save(new ApprovalDecision(null, instance.getId(), "tom", Decision.APPROVED,
                "old decision", enteredAt.minusSeconds(10), enteredAt.minusSeconds(10)));

        var gate = service.checkApprovalGate(instance.getId());

        assertThat(gate.approvedCount()).isZero();
    }

    @Test
    void shouldReportGateMetWhenRequiredApprovalsReached() {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null);
        var gate = service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null);

        assertThat(gate.approvedCount()).isEqualTo(2);
        assertThat(gate.met()).isTrue();
    }

    @Test
    void shouldTreatZeroRequiredApprovalsAsImmediatelyMet() {
        var instance = newInstance("deploy", Instant.now().minusSeconds(60));

        var gate = service.checkApprovalGate(instance.getId());

        assertThat(gate.requiredApprovals()).isZero();
        assertThat(gate.met()).isTrue();
    }

    @Test
    void shouldRejectApprovalOnStageWithoutApprovers() {
        var instance = newInstance("draft", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null))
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

        // Each call reports its own rejection as a value so both outcomes can be asserted.
        var outcomes = runConcurrently(
                () -> attempt(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, "first")),
                () -> attempt(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, "second")));

        assertThat(outcomes.stream().filter(ApprovalGateStatus.class::isInstance)).hasSize(1);
        assertThat(outcomes.stream().filter(DomainRuleViolation.class::isInstance)).hasSize(1);
        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(1);
    }

    // Timing-dependent: the two calls only race if they interleave. When they do, the assertions are
    // lock-sensitive: without the row lock both calls can count 1 and report the gate unmet.
    // The same-persona test and the lock-metadata test are the deterministic proofs.
    @Test
    void shouldReportSerialisedGateStatusesForTwoConcurrentDistinctApprovals() throws Exception {
        var instance = newInstance("proposal", Instant.now().minusSeconds(60));

        var outcomes = runConcurrently(
                () -> attempt(() -> service.recordApproval(instance.getId(), "tom", Decision.APPROVED, null)),
                () -> attempt(() -> service.recordApproval(instance.getId(), "paul", Decision.APPROVED, null)));

        // Both calls must succeed and return a gate status (no domain or FK errors).
        var statuses = outcomes.stream().map(ApprovalGateStatus.class::cast).toList();
        assertThat(statuses).hasSize(2);
        // Serialised: the first call counts 1 and the second, which waits for the row lock, counts 2.
        assertThat(statuses).extracting(ApprovalGateStatus::approvedCount).containsExactlyInAnyOrder(1L, 2L);
        assertThat(statuses).filteredOn(ApprovalGateStatus::met).hasSize(1);
        assertThat(decisions.findByWorkflowInstanceId(instance.getId())).hasSize(2);
        assertThat(service.checkApprovalGate(instance.getId()).approvedCount()).isEqualTo(2);
    }

    // Runs both tasks as close to simultaneously as possible and returns their results in input order.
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

    // Returns the gate status on success, or the domain rule violation it raised.
    private static Object attempt(Callable<ApprovalGateStatus> call) {
        try {
            return call.call();
        } catch (DomainRuleViolation e) {
            return e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private WorkflowInstance newInstance(String stage, Instant enteredAt) {
        return newInstance(stage, enteredAt, WorkItemView.DEFAULT_PROJECT_ID);
    }

    private WorkflowInstance newInstance(String stage, Instant enteredAt, UUID projectId) {
        String key = "approval-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Approval test", "1.0",
                DEFINITION, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Approval test", "", "FEATURE", "HIGH", "test", "lena", projectId)).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), stage,
                enteredAt, enteredAt, enteredAt));
    }
}
