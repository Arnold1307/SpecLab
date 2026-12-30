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

    public JitUserProvisioningService(AppUserRepository users, Personas personas, Projects projects) {
        this.users = users;
        this.personas = personas;
        this.projects = projects;
    }

    @Transactional
    public AppUser provisionAndSync(OAuth2User oauth2User) {
        String username = extractUsername(oauth2User);
        String displayName = extractDisplayName(oauth2User, username);

        // Find or create persona & user
        AppUser user = users.findByUsername(username).orElseGet(() -> {
            // Provision persona first if absent
            personas.provisionIfAbsent(username, displayName, Role.DEV, "#4F46E5");
            AppUser newUser = new AppUser(
                    username,
                    "{noop}sso-managed-" + UUID.randomUUID(),
                    username,
                    false
            );
            return users.save(newUser);
        });

        // Extract groups from token claims
        Set<String> idpGroups = extractGroups(oauth2User);

        // Synchronize project memberships based on mapped IdP groups
        projects.syncIdpGroups(user.getPersonaId(), idpGroups);

        return user;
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
