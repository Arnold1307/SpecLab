package de.acme.speclab.workshop.infrastructure;
import de.acme.speclab.workshop.domain.Decision;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface DecisionRepository extends JpaRepository<Decision, UUID> {
    /** Reihenfolge nach Entstehung – ein Bearbeiten verschiebt die Entscheidung in der Liste nicht. */
    List<Decision> findBySessionIdOrderByCreatedAtAsc(UUID sessionId);
}
