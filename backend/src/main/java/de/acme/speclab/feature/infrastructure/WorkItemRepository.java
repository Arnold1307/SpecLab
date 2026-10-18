package de.acme.speclab.feature.infrastructure;

import de.acme.speclab.feature.domain.WorkItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkItemRepository extends JpaRepository<WorkItem, UUID> {
    Optional<WorkItem> findByKey(String key);
    boolean existsByKey(String key);
    List<WorkItem> findByProjectId(UUID projectId);
}
