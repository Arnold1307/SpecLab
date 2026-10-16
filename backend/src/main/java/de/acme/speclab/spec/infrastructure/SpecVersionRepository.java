package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.domain.SpecVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpecVersionRepository extends JpaRepository<SpecVersion, UUID> {
    List<SpecVersion> findByWorkItemIdOrderByVersionNoAsc(UUID workItemId);
    Optional<SpecVersion> findTopByWorkItemIdOrderByVersionNoDesc(UUID workItemId);
}
