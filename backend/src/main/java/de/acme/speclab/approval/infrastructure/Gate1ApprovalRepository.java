package de.acme.speclab.approval.infrastructure;

import de.acme.speclab.approval.domain.Approval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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
    // Task 2: JOIN FETCH statt abgeleiteter Query, weil spring.jpa.open-in-view=false ist
    // (application.yml). ApprovalController/-Service mappen Approval -> ApprovalView
    // (approval.getPersona().getName() etc.) nach Rückkehr aus der @Transactional-Methode, was
    // sonst eine LazyInitializationException wirft.
    @Query("select a from Gate1Approval a join fetch a.persona join fetch a.specVersion where a.specVersion.id = :specVersionId")
    List<Approval> findBySpecVersionId(@Param("specVersionId") UUID specVersionId);

    Optional<Approval> findBySpecVersionIdAndPersonaId(UUID specVersionId, String personaId);
    List<Approval> findByPersonaId(String personaId);
}
