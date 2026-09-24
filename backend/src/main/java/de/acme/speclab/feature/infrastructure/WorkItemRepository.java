package de.acme.speclab.feature.infrastructure;

import de.acme.speclab.feature.domain.WorkItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface WorkItemRepository extends JpaRepository<WorkItem, UUID> {
    Optional<WorkItem> findByKey(String key);
    boolean existsByKey(String key);
}
