package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.DomainRuleViolation;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountService {
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final Personas personas;
    /** Hash of a random secret, computed once with the same encoder (and cost) as real accounts. */
    private final String dummyHash;

    public AccountService(AppUserRepository users, PasswordEncoder encoder, Personas personas) {
        this.users = users;
        this.encoder = encoder;
        this.personas = personas;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AppUser create(String username, String rawPassword, String personaId, boolean admin) {
        String name = normalize(username);
        if (name.isEmpty()) throw new DomainRuleViolation("Benutzername darf nicht leer sein");
        if (rawPassword == null || rawPassword.isEmpty()) throw new DomainRuleViolation("Passwort darf nicht leer sein");
        if (personas.find(personaId).isEmpty()) throw new DomainRuleViolation("Unbekannte Persona: " + personaId);
        if (users.existsByUsername(name)) throw new DomainRuleViolation("Benutzername bereits vergeben");
        if (users.existsByPersonaId(personaId)) throw new DomainRuleViolation("Persona ist bereits mit einem Konto verknüpft");
        return users.saveAndFlush(new AppUser(name, encoder.encode(rawPassword), personaId, admin));
    }

    /**
     * Unknown and disabled users still pay one full hash check against {@link #dummyHash}, so the
     * response time does not reveal whether an account exists.
     */
    @Transactional(readOnly = true)
    public Optional<AppUser> authenticate(String username, String rawPassword) {
        if (username == null || rawPassword == null) return Optional.empty();
        Optional<AppUser> user = users.findByUsername(normalize(username)).filter(AppUser::isEnabled);
        if (user.isEmpty()) {
            encoder.matches(rawPassword, dummyHash);
            return Optional.empty();
        }
        return user.filter(u -> encoder.matches(rawPassword, u.getPasswordHash()));
    }

    @Transactional(readOnly = true)
    public long count() {
        return users.count();
    }

    private static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }
}
