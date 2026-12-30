package de.acme.speclab.release.infrastructure;

import de.acme.speclab.release.domain.DemoPhase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DemoPhaseRepository extends JpaRepository<DemoPhase, UUID> {
    List<DemoPhase> findByReleaseId(UUID releaseId);
    Optional<DemoPhase> findByReleaseIdAndPhase(UUID releaseId, DemoPhase.Phase phase);
}
