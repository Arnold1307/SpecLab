package de.acme.speclab.cycle.infrastructure;

import de.acme.speclab.cycle.domain.Cycle;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CycleRepository extends JpaRepository<Cycle, UUID> {
    List<Cycle> findByProjectIdOrderByStartsOnAsc(UUID projectId);
    Optional<Cycle> findFirstByProjectIdAndState(UUID projectId, String state);
}
