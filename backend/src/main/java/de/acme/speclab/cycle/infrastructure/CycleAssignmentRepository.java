package de.acme.speclab.cycle.infrastructure;

import de.acme.speclab.cycle.domain.CycleAssignment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CycleAssignmentRepository extends JpaRepository<CycleAssignment, UUID> {
    List<CycleAssignment> findByCycleId(UUID cycleId);
    List<CycleAssignment> findByWorkItemIdIn(List<UUID> workItemIds);
}
