package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.ApprovalDecision;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    List<ApprovalDecision> findByWorkflowInstanceId(UUID workflowInstanceId);
    List<ApprovalDecision> findByPersonaIdOrderByDecidedAtDesc(String personaId);
    long countByWorkflowInstanceIdAndDecision(UUID workflowInstanceId, ApprovalDecision.Decision decision);

    // The schema has no stage column on workflow_approvals; a decision belongs to the current stage
    // when it was made at or after the instance entered that stage.
    long countByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
            UUID workflowInstanceId, ApprovalDecision.Decision decision, Instant since);
    boolean existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
            UUID workflowInstanceId, String personaId, Instant since);
    Optional<ApprovalDecision> findFirstByWorkflowInstanceIdAndDecidedAtGreaterThanEqualOrderByDecidedAtDesc(
            UUID workflowInstanceId, Instant since);
}
