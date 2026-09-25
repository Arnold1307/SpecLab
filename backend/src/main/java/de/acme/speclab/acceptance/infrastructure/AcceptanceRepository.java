package de.acme.speclab.acceptance.infrastructure;

import de.acme.speclab.acceptance.domain.Acceptance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AcceptanceRepository extends JpaRepository<Acceptance, UUID> {
    List<Acceptance> findBySpecVersionId(UUID specVersionId);
    Optional<Acceptance> findBySpecVersionIdAndPersonaId(UUID specVersionId, String personaId);
    List<Acceptance> findByPersonaId(String personaId);
}
