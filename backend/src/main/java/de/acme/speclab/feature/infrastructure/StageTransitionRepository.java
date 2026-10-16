package de.acme.speclab.feature.infrastructure;

import de.acme.speclab.feature.domain.StageTransition;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface StageTransitionRepository extends JpaRepository<StageTransition, UUID> {
    List<StageTransition> findByWorkItemIdOrderByAtAsc(UUID workItemId);
}
