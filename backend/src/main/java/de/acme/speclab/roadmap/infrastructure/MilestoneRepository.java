package de.acme.speclab.roadmap.infrastructure;

import de.acme.speclab.roadmap.domain.Milestone;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MilestoneRepository extends JpaRepository<Milestone, UUID> {
    List<Milestone> findByProjectIdOrderByTargetOnAsc(UUID projectId);
}
