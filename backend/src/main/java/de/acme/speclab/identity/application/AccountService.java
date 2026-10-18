package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountService {
    /** Minimum length for a password chosen by the user (password change, bootstrap admin). */
    public static final int MIN_PASSWORD_LENGTH = 10;

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final Personas personas;
    private final de.acme.speclab.identity.infrastructure.ApiTokenRepository tokens;
    private final org.springframework.context.ApplicationEventPublisher events;
    /** Hash of a random secret, computed once with the same encoder (and cost) as real accounts. */
    private final String dummyHash;

    public AccountService(AppUserRepository users, PasswordEncoder encoder, Personas personas,
            de.acme.speclab.identity.infrastructure.ApiTokenRepository tokens,
            org.springframework.context.ApplicationEventPublisher events) {
        this.users = users;
        this.encoder = encoder;
        this.personas = personas;
        this.tokens = tokens;
        this.events = events;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AppUser create(String username, String rawPassword, String personaId, boolean admin) {
        String name = normalize(username);
        if (name.isEmpty()) throw new InvalidAccountInput("Benutzername darf nicht leer sein");
        if (rawPassword == null || rawPassword.isBlank()) throw new InvalidAccountInput("Passwort darf nicht leer sein");
        if (personaId == null || personas.find(personaId).isEmpty()) throw new InvalidAccountInput("Unbekannte Persona: " + personaId);
        if (users.existsByUsername(name)) throw new DomainRuleViolation("Benutzername bereits vergeben");
        if (users.existsByPersonaId(personaId)) throw new DomainRuleViolation("Persona ist bereits mit einem Konto verknüpft");
        try {
            return users.saveAndFlush(new AppUser(name, encoder.encode(rawPassword), personaId, admin));
        } catch (DataIntegrityViolationException e) {
            // Concurrent create won the race on the username or persona unique constraint.
            throw new DomainRuleViolation("Benutzername oder Persona bereits vergeben", e);
        }
    }

    @Transactional(readOnly = true)
    public List<AppUser> list() {
        return users.findAll(Sort.by("username"));
    }

    /** Refuses to disable the last enabled admin, which would lock everyone out of administration. */
    @Transactional
    public AppUser setEnabled(UUID accountId, boolean enabled) {
        AppUser user = find(accountId);
        if (!enabled && user.isAdmin() && user.isEnabled() && users.countByAdminTrueAndEnabledTrue() <= 1) {
            throw new DomainRuleViolation("Der letzte aktive Admin kann nicht deaktiviert werden");
        }
        user.setEnabled(enabled);
        return user;
    }

    @Transactional
    public AppUser setAuditor(UUID accountId, boolean auditor) {
        AppUser user = find(accountId);
        if (user.isAdmin() && auditor) throw new InvalidAccountInput("Admin und Auditor sind getrennte Kontorollen");
        user.setAuditor(auditor);
        if (auditor) tokens.findByCreatorPersonaId(user.getPersonaId()).forEach(t -> t.revoke());
        events.publishEvent(new de.acme.speclab.audit.AuditEvent("system", de.acme.speclab.audit.ActorKind.SYSTEM,
                null, "ACCOUNT_AUDITOR_ROLE_CHANGED", "ACCOUNT", accountId.toString(), java.util.Map.of("auditor", auditor)));
        return user;
    }

    /** Wrong current password and a too-short new password are {@link InvalidAccountInput}. */
    @Transactional
    public void changePassword(UUID accountId, String currentPassword, String newPassword) {
        AppUser user = find(accountId);
        if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidAccountInput("Aktuelles Passwort ist falsch");
        }
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidAccountInput("Neues Passwort muss mindestens " + MIN_PASSWORD_LENGTH + " Zeichen haben");
        }
        user.changePasswordHash(encoder.encode(newPassword));
    }

    @Transactional(readOnly = true)
    public AppUser find(UUID accountId) {
        return users.findById(accountId).orElseThrow(() -> new NotFoundException("Konto nicht gefunden"));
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
