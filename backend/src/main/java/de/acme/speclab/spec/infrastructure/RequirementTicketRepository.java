package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.domain.RequirementTicket;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RequirementTicketRepository extends JpaRepository<RequirementTicket, UUID> {
    List<RequirementTicket> findByWorkItemId(UUID workItemId);

    /** Sperrt die Zuordnung, damit zwei gleichzeitige Bestätigungen nicht zweimal anlegen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RequirementTicket r where r.requirementKey = :key")
    Optional<RequirementTicket> findForUpdate(@Param("key") UUID key);
}
