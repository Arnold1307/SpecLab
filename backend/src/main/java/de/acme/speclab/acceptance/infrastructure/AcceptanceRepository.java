package de.acme.speclab.acceptance.infrastructure;

import de.acme.speclab.acceptance.domain.Acceptance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AcceptanceRepository extends JpaRepository<Acceptance, UUID> {
    // Task 3: JOIN FETCH statt abgeleiteter Query, weil spring.jpa.open-in-view=false ist
    // (application.yml). AcceptanceService.acceptancesFor(...) mappt Acceptance -> AcceptanceView
    // (acceptance.getPersona().getName() etc.) innerhalb der eigenen @Transactional-Methode; ohne
    // JOIN FETCH wären persona/specVersion LAZY-Proxies und der Zugriff würfe eine
    // LazyInitializationException, sobald außerhalb der Transaktion darauf zugegriffen wird
    // (z. B. beim Serialisieren der Controller-Response). Siehe Gate1ApprovalRepository (Task 2).
    @Query("select a from Acceptance a join fetch a.persona join fetch a.specVersion where a.specVersion.id = :specVersionId")
    List<Acceptance> findBySpecVersionId(@Param("specVersionId") UUID specVersionId);

    Optional<Acceptance> findBySpecVersionIdAndPersonaId(UUID specVersionId, String personaId);
    List<Acceptance> findByPersonaId(String personaId);
}
