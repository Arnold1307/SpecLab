package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.Projects;
import de.acme.speclab.shared.Role;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JitUserProvisioningServiceTest {

    @Mock private AppUserRepository users;
    @Mock private Personas personas;
    @Mock private Projects projects;

    private final AuthProperties properties = new AuthProperties();
    private JitUserProvisioningService service;

    @BeforeEach
    void setUp() {
        service = new JitUserProvisioningService(users, personas, projects, properties);
        lenient().when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(users.findBySsoIssuerAndSsoSubject(any(), any())).thenReturn(Optional.empty());
        lenient().when(users.findByUsername(any())).thenReturn(Optional.empty());
        lenient().when(personas.find(any())).thenReturn(Optional.empty());
    }

    private static OAuth2User idpUser(String subject, String username, Map<String, Object> extra) {
        Map<String, Object> claims = new HashMap<>(extra);
        claims.put("iss", "https://idp.example");
        claims.put("sub", subject);
        claims.put("preferred_username", username);
        return new DefaultOAuth2User(List.of(), claims, "sub");
    }

    private void assertRejected(OAuth2User user, SsoLoginRejected.Reason reason) {
        assertThatThrownBy(() -> service.provisionAndSync(user, "company"))
                .isInstanceOfSatisfying(SsoLoginRejected.class, e -> assertThat(e.reason()).isEqualTo(reason));
        verify(projects, never()).syncIdpGroups(any(), any());
    }

    @Test
    void shouldProvisionNewUserAndSyncGroups() {
        AppUser user = service.provisionAndSync(idpUser("s-1", "jane.doe",
                Map.of("name", "Jane Doe", "groups", List.of("developers", "product-owners"))), "company");

        assertThat(user.getUsername()).isEqualTo("jane.doe");
        assertThat(user.getPersonaId()).isEqualTo("jane.doe");
        assertThat(user.isLinkedToSso()).isTrue();
        verify(personas).provisionIfAbsent(eq("jane.doe"), eq("Jane Doe"), eq(Role.DEV), eq("#4F46E5"));
        verify(projects).syncIdpGroups(eq("jane.doe"), eq(Set.of("developers", "product-owners")));
    }

    @Test
    void shouldFindLinkedAccountEvenIfTheUsernameChanged() {
        AppUser linked = new AppUser("old.name", "h", "old_persona", false);
        linked.linkSso("https://idp.example", "s-1");
        when(users.findBySsoIssuerAndSsoSubject("https://idp.example", "s-1")).thenReturn(Optional.of(linked));

        AppUser user = service.provisionAndSync(idpUser("s-1", "new.name", Map.of("groups", List.of("devs"))), "company");

        assertThat(user).isSameAs(linked);
        verify(projects).syncIdpGroups("old_persona", Set.of("devs"));
    }

    @Test
    void shouldNotTakeOverLocalAccountWithTheSameUsername() {
        when(users.findByUsername("boss")).thenReturn(Optional.of(new AppUser("boss", "{bcrypt}x", "boss", true)));
        assertRejected(idpUser("attacker", "boss", Map.of()), SsoLoginRejected.Reason.ACCOUNT_CONFLICT);
    }

    @Test
    void shouldNotTakeOverAccountLinkedToAnotherSubject() {
        AppUser linked = new AppUser("jane", "h", "jane", false);
        linked.linkSso("https://idp.example", "s-1");
        when(users.findByUsername("jane")).thenReturn(Optional.of(linked));
        properties.setLinkSsoByUsername(true);
        assertRejected(idpUser("s-2", "jane", Map.of()), SsoLoginRejected.Reason.ACCOUNT_CONFLICT);
    }

    @Test
    void shouldNotTakeOverExistingPersonaWithoutAccount() {
        when(personas.find("paul")).thenReturn(Optional.of(mock(de.acme.speclab.persona.PersonaView.class)));
        assertRejected(idpUser("s-9", "paul", Map.of()), SsoLoginRejected.Reason.ACCOUNT_CONFLICT);
    }

    @Test
    void shouldRejectDisabledAccounts() {
        AppUser linked = new AppUser("gone", "h", "gone", false);
        linked.linkSso("https://idp.example", "s-1");
        linked.setEnabled(false);
        when(users.findBySsoIssuerAndSsoSubject("https://idp.example", "s-1")).thenReturn(Optional.of(linked));
        assertRejected(idpUser("s-1", "gone", Map.of()), SsoLoginRejected.Reason.ACCOUNT_DISABLED);
    }

    @Test
    void shouldLinkEarlierSsoAccountOnNextLogin() {
        AppUser earlier = new AppUser("jane", AppUser.SSO_PASSWORD_PREFIX + "x", "jane", false);
        when(users.findByUsername("jane")).thenReturn(Optional.of(earlier));

        assertThat(service.provisionAndSync(idpUser("s-1", "jane", Map.of()), "company")).isSameAs(earlier);
        assertThat(earlier.isLinkedToSso()).isTrue();
    }

    @Test
    void shouldLinkLocalAccountOnlyWhenConfigured() {
        AppUser local = new AppUser("existing.user", "somehash", "existing_persona", true);
        when(users.findByUsername("existing.user")).thenReturn(Optional.of(local));
        properties.setLinkSsoByUsername(true);

        assertThat(service.provisionAndSync(idpUser("s-1", "existing.user", Map.of("groups", List.of("admins"))), "company"))
                .isSameAs(local);
        verify(projects).syncIdpGroups("existing_persona", Set.of("admins"));
    }

    @Test
    void shouldExtractNestedKeycloakRoles() {
        service.provisionAndSync(idpUser("s-1", "keycloak.user", Map.of("realm_access",
                Map.of("roles", List.of("offline_access", "uma_authorization", "speclab_devs")))), "company");

        verify(projects).syncIdpGroups(eq("keycloak.user"), eq(Set.of("offline_access", "uma_authorization", "speclab_devs")));
    }
}
