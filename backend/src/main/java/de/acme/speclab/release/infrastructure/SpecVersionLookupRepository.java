package de.acme.speclab.release.infrastructure;

import de.acme.speclab.spec.domain.SpecVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

// Gleiches Muster wie WorkItemLookupRepository: spec.domain.SpecVersion ist @NamedInterface
// ("domain") offen, spec.infrastructure.SpecVersionRepository (das eigentliche Repository) nicht.
// DemoSimulationService braucht die aktuellste SpecVersion zu einem WorkItem, um ein Release
// anzulegen (der Brief geht von einem nicht existierenden WorkItem.getLatestSpec() aus) – dieses
// schlanke, schreibgeschützte Zweit-Repository löst das, ohne spec.infrastructure zu öffnen.
@Repository
public interface SpecVersionLookupRepository extends JpaRepository<SpecVersion, UUID> {
    Optional<SpecVersion> findTopByWorkItemIdOrderByVersionNoDesc(UUID workItemId);
}
