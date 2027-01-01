package de.acme.speclab.identity.application;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.identity.domain.ApiToken;
import de.acme.speclab.identity.infrastructure.ApiTokenRepository;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiTokenService {

    public static final Set<String> ALLOWED_SCOPES = Set.of(
            "workflow:read",
            "workflow:trigger",
            "spec:read",
            "spec:write",
            "spec:export",
            "project:read",
            "idea:import"
    );

    public record CreatedApiToken(ApiToken token, String rawToken) {}

    private final ApiTokenRepository tokens;
    private final AppUserRepository users;
    private final ApplicationEventPublisher events;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiTokenService(ApiTokenRepository tokens, AppUserRepository users) {
        this(tokens, users, null);
    }

    @Autowired
    public ApiTokenService(ApiTokenRepository tokens, AppUserRepository users, ApplicationEventPublisher events) {
        this.tokens = tokens;
        this.users = users;
        this.events = events;
    }

    @Transactional
    public CreatedApiToken createToken(String name, String creatorPersonaId, UUID projectId,
                                       Set<String> scopes, Instant expiresAt) {
        if (name == null || name.isBlank()) {
            throw new DomainRuleViolation("Token-Name darf nicht leer sein.");
        }
        if (creatorPersonaId == null || creatorPersonaId.isBlank()) {
            throw new DomainRuleViolation("Ersteller darf nicht leer sein.");
        }
        if (scopes == null || scopes.isEmpty()) {
            throw new DomainRuleViolation("Mindestens ein Scope muss vergeben werden.");
        }
        if (scopes.contains("workflow:approve")) {
            throw new DomainRuleViolation("Workflow gates cannot be approved via API tokens.");
        }
        for (String scope : scopes) {
            if (!ALLOWED_SCOPES.contains(scope)) {
                throw new DomainRuleViolation("Ungültiger Scope: " + scope);
            }
        }
        if (scopes.contains("spec:export") && projectId == null) {
            throw new DomainRuleViolation("Der Scope spec:export braucht ein Projekt.");
        }
        if (scopes.contains("idea:import") && projectId == null) {
            throw new DomainRuleViolation("Der Scope idea:import braucht ein Projekt.");
        }
        if (expiresAt != null && expiresAt.isBefore(Instant.now())) {
            throw new DomainRuleViolation("Ablaufdatum darf nicht in der Vergangenheit liegen.");
        }

        byte[] randomBytes = new byte[24];
        secureRandom.nextBytes(randomBytes);
        String rawToken = "slk_" + HexFormat.of().formatHex(randomBytes);
        String prefix = rawToken.substring(0, 12);
        String tokenHash = hashToken(rawToken);

        ApiToken token = new ApiToken(UUID.randomUUID(), name.trim(), tokenHash, prefix,
                creatorPersonaId.trim(), projectId, scopes, expiresAt);
        ApiToken saved = tokens.save(token);

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    creatorPersonaId.trim(),
                    ActorKind.USER,
                    projectId,
                    "API_TOKEN_CREATED",
                    "API_TOKEN",
                    saved.getId().toString(),
                    Map.of("scopes", String.join(",", saved.getScopes()))
            ));
        }

        return new CreatedApiToken(saved, rawToken);
    }

    @Transactional
    public Optional<ApiToken> authenticate(String rawToken) {
        if (rawToken == null || !rawToken.startsWith("slk_")) {
            return Optional.empty();
        }
        String tokenHash = hashToken(rawToken);
        Optional<ApiToken> opt = tokens.findByTokenHash(tokenHash);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        ApiToken token = opt.get();
        if (!token.isValid()) {
            return Optional.empty();
        }
        // A token acts for its creator: it stops working while that account is disabled.
        if (users.findByPersonaId(token.getCreatorPersonaId()).filter(u -> !u.isEnabled()).isPresent()) {
            return Optional.empty();
        }
        token.recordUsage(Instant.now());
        tokens.save(token);
        return Optional.of(token);
    }

    public List<ApiToken> listTokensForPersona(String personaId) {
        return tokens.findByCreatorPersonaId(personaId);
    }

    public List<ApiToken> listTokensForProject(UUID projectId) {
        return tokens.findByProjectId(projectId);
    }

    @Transactional
    public void revokeToken(UUID tokenId, String personaId, boolean isOrgAdmin) {
        ApiToken token = tokens.findById(tokenId)
                .orElseThrow(() -> new NotFoundException("API-Token nicht gefunden."));
        if (!isOrgAdmin && !token.getCreatorPersonaId().equals(personaId)) {
            throw new DomainRuleViolation("Keine Berechtigung zum Widerrufen dieses Tokens.");
        }
        token.revoke();
        tokens.save(token);

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    personaId,
                    ActorKind.USER,
                    token.getProjectId(),
                    "API_TOKEN_REVOKED",
                    "API_TOKEN",
                    token.getId().toString(),
                    Map.of()
            ));
        }
    }

    public static String hashToken(String rawToken) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
