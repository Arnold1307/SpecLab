package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpecVersionRepository extends JpaRepository<SpecVersion, UUID> {
    List<SpecVersion> findByWorkItemIdOrderByVersionNoAsc(UUID workItemId);
    Optional<SpecVersion> findTopByWorkItemIdOrderByVersionNoDesc(UUID workItemId);

    /** Sperrt die Version, damit Ticket-Bestätigungen derselben Version nacheinander laufen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from SpecVersion v where v.id = :id")
    Optional<SpecVersion> findForUpdate(@Param("id") UUID id);
}
