package de.acme.speclab.review.infrastructure;

import de.acme.speclab.review.domain.Approval;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ApprovalRepository extends JpaRepository<Approval, UUID> {
    List<Approval> findBySpecVersionIdOrderByAtAsc(UUID specVersionId);
    boolean existsBySpecVersionIdAndPersonaId(UUID specVersionId, String personaId);
    List<Approval> findBySpecVersionIdInAndVerdictOrderByAtDesc(List<UUID> specVersionIds, String verdict);
}
