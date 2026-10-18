package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.Projects;
import de.acme.speclab.shared.Role;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.user.OAuth2User;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JitUserProvisioningServiceTest {

    @Mock private AppUserRepository users;
    @Mock private Personas personas;
    @Mock private Projects projects;
    @Mock private OAuth2User oAuth2User;

    private JitUserProvisioningService service;

    @BeforeEach
    void setUp() {
        service = new JitUserProvisioningService(users, personas, projects);
    }

    @Test
    void shouldProvisionNewUserAndSyncGroups() {
        when(oAuth2User.getAttribute("preferred_username")).thenReturn("jane.doe");
        when(oAuth2User.getAttribute("name")).thenReturn("Jane Doe");
        when(oAuth2User.getAttribute("groups")).thenReturn(List.of("developers", "product-owners"));
        when(oAuth2User.getAttribute("roles")).thenReturn(null);
        when(oAuth2User.getAttribute("speclab_groups")).thenReturn(null);
        when(oAuth2User.getAttribute("realm_access")).thenReturn(null);

        when(users.findByUsername("jane.doe")).thenReturn(Optional.empty());
        when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        AppUser user = service.provisionAndSync(oAuth2User);

        assertThat(user.getUsername()).isEqualTo("jane.doe");
        assertThat(user.getPersonaId()).isEqualTo("jane.doe");
        verify(personas).provisionIfAbsent(eq("jane.doe"), eq("Jane Doe"), eq(Role.DEV), eq("#4F46E5"));
        verify(projects).syncIdpGroups(eq("jane.doe"), eq(Set.of("developers", "product-owners")));
    }

    @Test
    void shouldReuseExistingUserAndSyncGroups() {
        when(oAuth2User.getAttribute("preferred_username")).thenReturn("existing.user");
        when(oAuth2User.getAttribute("name")).thenReturn("Existing User");
        when(oAuth2User.getAttribute("groups")).thenReturn(List.of("admins"));
        when(oAuth2User.getAttribute("roles")).thenReturn(null);
        when(oAuth2User.getAttribute("speclab_groups")).thenReturn(null);
        when(oAuth2User.getAttribute("realm_access")).thenReturn(null);

        AppUser existingUser = new AppUser("existing.user", "somehash", "existing_persona", true);
        when(users.findByUsername("existing.user")).thenReturn(Optional.of(existingUser));

        AppUser user = service.provisionAndSync(oAuth2User);

        assertThat(user.getPersonaId()).isEqualTo("existing_persona");
        verify(projects).syncIdpGroups(eq("existing_persona"), eq(Set.of("admins")));
    }

    @Test
    void shouldExtractNestedKeycloakRoles() {
        when(oAuth2User.getAttribute("preferred_username")).thenReturn("keycloak.user");
        when(oAuth2User.getAttribute("name")).thenReturn("Keycloak User");
        when(oAuth2User.getAttribute("groups")).thenReturn(null);
        when(oAuth2User.getAttribute("roles")).thenReturn(null);
        when(oAuth2User.getAttribute("speclab_groups")).thenReturn(null);
        when(oAuth2User.getAttribute("realm_access")).thenReturn(Map.of("roles", List.of("offline_access", "uma_authorization", "speclab_devs")));

        when(users.findByUsername("keycloak.user")).thenReturn(Optional.of(new AppUser("keycloak.user", "h", "keycloak.user", false)));

        service.provisionAndSync(oAuth2User);

        verify(projects).syncIdpGroups(eq("keycloak.user"), eq(Set.of("offline_access", "uma_authorization", "speclab_devs")));
    }
}
