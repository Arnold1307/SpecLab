package de.acme.speclab.feature.infrastructure;

import de.acme.speclab.feature.domain.TriageItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TriageItemRepository extends JpaRepository<TriageItem, UUID> {
    List<TriageItem> findByState(String state);
}
