package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.WorkflowInstance;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, UUID> {
    Optional<WorkflowInstance> findByWorkItemId(UUID workItemId);
    List<WorkflowInstance> findByCurrentStageOrderByStageEnteredAtAsc(String currentStage);
    List<WorkflowInstance> findByCurrentStageIn(List<String> stages);
}
