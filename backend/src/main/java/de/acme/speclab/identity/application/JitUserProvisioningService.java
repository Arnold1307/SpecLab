package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.Projects;
import de.acme.speclab.shared.Role;
import java.util.*;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JitUserProvisioningService {

    private final AppUserRepository users;
    private final Personas personas;
    private final Projects projects;
    private final AuthProperties properties;

    public JitUserProvisioningService(AppUserRepository users, Personas personas, Projects projects,
                                      AuthProperties properties) {
        this.users = users;
        this.personas = personas;
        this.projects = projects;
        this.properties = properties;
    }

    /**
     * The account belongs to the provider's issuer and subject. The username is only a suggestion for new
     * accounts: it can be changed or reassigned at the provider and must never open somebody else's account.
     *
     * @throws SsoLoginRejected if the account is disabled or the username already belongs to someone else
     */
    @Transactional
    public AppUser provisionAndSync(OAuth2User oauth2User, String registrationId) {
        String issuer = extractIssuer(oauth2User, registrationId);
        String subject = extractSubject(oauth2User);

        AppUser user = users.findBySsoIssuerAndSsoSubject(issuer, subject)
                .orElseGet(() -> linkOrCreate(oauth2User, issuer, subject));
        if (!user.isEnabled()) throw new SsoLoginRejected(SsoLoginRejected.Reason.ACCOUNT_DISABLED);

        // Extract groups from token claims
        Set<String> idpGroups = extractGroups(oauth2User);

        // Synchronize project memberships based on mapped IdP groups
        projects.syncIdpGroups(user.getPersonaId(), idpGroups);

        return user;
    }

    private AppUser linkOrCreate(OAuth2User oauth2User, String issuer, String subject) {
        String username = extractUsername(oauth2User);
        if (username.isEmpty()) throw new SsoLoginRejected(SsoLoginRejected.Reason.NO_USABLE_IDENTITY);

        AppUser user = users.findByUsername(username).orElse(null);
        if (user != null) {
            if (!user.isEnabled()) throw new SsoLoginRejected(SsoLoginRejected.Reason.ACCOUNT_DISABLED);
            boolean mayLink = user.isUnlinkedSsoAccount() || properties.isLinkSsoByUsername();
            if (user.isLinkedToSso() || !mayLink) throw new SsoLoginRejected(SsoLoginRejected.Reason.ACCOUNT_CONFLICT);
        } else {
            // A persona carries project roles, so an existing one is as protected as an existing account.
            boolean personaTaken = users.existsByPersonaId(username)
                    || (personas.find(username).isPresent() && !properties.isLinkSsoByUsername());
            if (personaTaken) throw new SsoLoginRejected(SsoLoginRejected.Reason.ACCOUNT_CONFLICT);
            personas.provisionIfAbsent(username, extractDisplayName(oauth2User, username), Role.DEV, "#4F46E5");
            user = new AppUser(username, AppUser.SSO_PASSWORD_PREFIX + UUID.randomUUID(), username, false);
        }
        user.linkSso(issuer, subject);
        return users.save(user);
    }

    /** OIDC providers send {@code iss}; plain OAuth2 providers are told apart by their registration. */
    static String extractIssuer(OAuth2User user, String registrationId) {
        Object issuer = user.getAttribute("iss");
        return issuer != null && !issuer.toString().isBlank() ? issuer.toString() : "registration:" + registrationId;
    }

    static String extractSubject(OAuth2User user) {
        Object subject = user.getAttribute("sub");
        String value = subject != null ? subject.toString() : user.getName();
        if (value == null || value.isBlank()) throw new SsoLoginRejected(SsoLoginRejected.Reason.NO_USABLE_IDENTITY);
        return value;
    }

    public static String extractUsername(OAuth2User user) {
        Object preferredUsername = user.getAttribute("preferred_username");
        if (preferredUsername != null && !preferredUsername.toString().isBlank()) {
            return sanitizeUsername(preferredUsername.toString());
        }
        Object email = user.getAttribute("email");
        if (email != null && !email.toString().isBlank()) {
            String emailStr = email.toString();
            int atIdx = emailStr.indexOf('@');
            return sanitizeUsername(atIdx > 0 ? emailStr.substring(0, atIdx) : emailStr);
        }
        return sanitizeUsername(user.getName());
    }

    public static String extractDisplayName(OAuth2User user, String fallback) {
        Object name = user.getAttribute("name");
        if (name != null && !name.toString().isBlank()) {
            return name.toString().trim();
        }
        Object givenName = user.getAttribute("given_name");
        if (givenName != null && !givenName.toString().isBlank()) {
            Object familyName = user.getAttribute("family_name");
            return familyName != null
                    ? (givenName + " " + familyName).trim()
                    : givenName.toString().trim();
        }
        return fallback;
    }

    public static Set<String> extractGroups(OAuth2User user) {
        Set<String> groups = new HashSet<>();
        collectGroupsFromAttribute(user.getAttribute("groups"), groups);
        collectGroupsFromAttribute(user.getAttribute("roles"), groups);
        collectGroupsFromAttribute(user.getAttribute("speclab_groups"), groups);

        // Also check nested Keycloak realm_access.roles
        Object realmAccess = user.getAttribute("realm_access");
        if (realmAccess instanceof Map<?, ?> map) {
            collectGroupsFromAttribute(map.get("roles"), groups);
        }

        return Collections.unmodifiableSet(groups);
    }

    private static void collectGroupsFromAttribute(Object attr, Set<String> target) {
        if (attr instanceof Collection<?> coll) {
            for (Object item : coll) {
                if (item != null) {
                    target.add(item.toString().trim());
                }
            }
        } else if (attr instanceof String str && !str.isBlank()) {
            for (String part : str.split(",")) {
                if (!part.isBlank()) {
                    target.add(part.trim());
                }
            }
        }
    }

    private static String sanitizeUsername(String input) {
        return input.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
    }
}
