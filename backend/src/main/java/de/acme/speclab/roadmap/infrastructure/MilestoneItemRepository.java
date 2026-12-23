package de.acme.speclab.roadmap.infrastructure;

import de.acme.speclab.roadmap.domain.MilestoneItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MilestoneItemRepository extends JpaRepository<MilestoneItem, UUID> {
    List<MilestoneItem> findByMilestoneId(UUID milestoneId);
    List<MilestoneItem> findByWorkItemIdIn(List<UUID> workItemIds);
}
