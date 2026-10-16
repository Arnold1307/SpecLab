package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.ApprovalDecision;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    List<ApprovalDecision> findByWorkflowInstanceId(UUID workflowInstanceId);
    List<ApprovalDecision> findByPersonaIdOrderByDecidedAtDesc(String personaId);
    long countByWorkflowInstanceIdAndDecision(UUID workflowInstanceId, ApprovalDecision.Decision decision);
}
