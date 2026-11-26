package de.acme.speclab.release.infrastructure;

import de.acme.speclab.feature.domain.WorkItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

// Read-only Lookup: release.application braucht eine echte, bereits initialisierte WorkItem-
// Instanz (u.a. für die synchrone item.getStage()-Prüfung), nicht nur eine Id. feature.domain ist
// als @NamedInterface("domain") offen (siehe feature/domain/package-info.java), feature.
// infrastructure (das "echte" WorkItemRepository) dagegen nicht. EntityManager.getReference(...)
// (das Muster aus Task 2/3 für genau diesen Fall) liefert einen Lazy-Proxy, dessen Initialisierung
// eine offene Hibernate-Session auf DEMSELBEN Thread braucht – DemoSimulationService.runPhases(...)
// läuft aber @Async auf einem eigenen Thread. Ein eigenes, schreibgeschütztes Spring-Data-Repository
// für WorkItem umgeht das vollständig: jeder Aufruf ist für sich transaktional (Spring Data Default)
// und liefert eine fertig geladene Entity zurück, unabhängig vom Aufrufer-Thread.
@Repository
public interface WorkItemLookupRepository extends JpaRepository<WorkItem, UUID> {
    Optional<WorkItem> findByKey(String key);
}
