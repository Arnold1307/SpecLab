package de.acme.speclab.workshop.infrastructure;
import de.acme.speclab.workshop.domain.WorkshopSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface WorkshopSessionRepository extends JpaRepository<WorkshopSession, UUID> {
    Optional<WorkshopSession> findByWorkItemId(UUID workItemId);
}
