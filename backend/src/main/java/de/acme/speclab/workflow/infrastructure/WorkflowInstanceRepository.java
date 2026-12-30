package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.WorkflowInstance;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, UUID> {
    Optional<WorkflowInstance> findByWorkItemId(UUID workItemId);
    List<WorkflowInstance> findByCurrentStageOrderByStageEnteredAtAsc(String currentStage);
    List<WorkflowInstance> findByCurrentStageIn(List<String> stages);

    // Serialises approval recording and gate checks per instance: the row lock is held until the
    // surrounding transaction commits, so a concurrent writer waits and then counts the committed rows.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WorkflowInstance w where w.id = :id")
    Optional<WorkflowInstance> findByIdForUpdate(@Param("id") UUID id);
}
