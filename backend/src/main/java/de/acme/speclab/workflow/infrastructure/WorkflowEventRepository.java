package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.WorkflowEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkflowEventRepository extends JpaRepository<WorkflowEvent, UUID> {
    List<WorkflowEvent> findByWorkflowInstanceIdOrderByCreatedAtDesc(UUID workflowInstanceId);
    List<WorkflowEvent> findByEventTypeOrderByCreatedAtDesc(String eventType);
}
