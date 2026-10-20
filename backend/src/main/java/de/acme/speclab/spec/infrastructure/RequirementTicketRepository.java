package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.domain.RequirementTicket;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequirementTicketRepository extends JpaRepository<RequirementTicket, UUID> {
    List<RequirementTicket> findByWorkItemId(UUID workItemId);
}
