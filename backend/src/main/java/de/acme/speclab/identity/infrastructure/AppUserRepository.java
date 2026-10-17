package de.acme.speclab.identity.infrastructure;

import de.acme.speclab.identity.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByUsername(String username);
    Optional<AppUser> findByPersonaId(String personaId);
    boolean existsByUsername(String username);
    boolean existsByPersonaId(String personaId);
    long countByAdminTrueAndEnabledTrue();
}
