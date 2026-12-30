package de.acme.speclab.identity.infrastructure;

import de.acme.speclab.identity.domain.ApiToken;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiTokenRepository extends JpaRepository<ApiToken, UUID> {
    Optional<ApiToken> findByTokenHash(String tokenHash);
    List<ApiToken> findByCreatorPersonaId(String creatorPersonaId);
    List<ApiToken> findByProjectId(UUID projectId);
}
