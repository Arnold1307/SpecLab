package de.acme.speclab.identity.infrastructure;

import de.acme.speclab.identity.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByUsername(String username);
    Optional<AppUser> findByPersonaId(String personaId);
    Optional<AppUser> findBySsoIssuerAndSsoSubject(String ssoIssuer, String ssoSubject);
    boolean existsByUsername(String username);
    boolean existsByPersonaId(String personaId);
    long countByAdminTrueAndEnabledTrue();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from AppUser u where u.enabled = false and u.disabledAt < :threshold")
    java.util.List<AppUser> findDepartedForPrivacy(@org.springframework.data.repository.query.Param("threshold") java.time.Instant threshold);
}
