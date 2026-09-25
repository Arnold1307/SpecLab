package de.acme.speclab.approval.infrastructure;

import de.acme.speclab.approval.domain.Approval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Hinweis: "Gate1ApprovalRepository" statt "ApprovalRepository" (Brief-Vorgabe), weil Spring
// Data JPA den Bean-Namen aus dem einfachen Interface-Namen ableitet, unabhängig vom Package.
// de.acme.speclab.review.infrastructure.ApprovalRepository (Stufe 1) belegt bereits den Bean-
// Namen "approvalRepository" – ohne Umbenennung schlägt der Anwendungsstart mit einer
// BeanDefinitionOverrideException fehl. Siehe task-1-report.md für Details.
@Repository
public interface Gate1ApprovalRepository extends JpaRepository<Approval, UUID> {
    List<Approval> findBySpecVersionId(UUID specVersionId);
    Optional<Approval> findBySpecVersionIdAndPersonaId(UUID specVersionId, String personaId);
    List<Approval> findByPersonaId(String personaId);
}
