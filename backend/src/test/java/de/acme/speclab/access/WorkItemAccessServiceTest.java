package de.acme.speclab.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.NotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Unit tests with the real {@link ProjectAccess} over mocked repositories: the role rules are exercised, not stubbed. */
@ExtendWith(MockitoExtension.class)
class WorkItemAccessServiceTest {

    @Mock WorkItems items;
    @Mock ProjectRepository projectRepository;
    @Mock ProjectMembershipRepository memberships;
    @Mock CurrentPersona persona;

    private WorkItemAccessService access;

    private final UUID projectId = UUID.randomUUID();
    private final UUID otherProjectId = UUID.randomUUID();
    private final Project project = new Project(projectId, "SPEC", "Spec Project", null, "standard-approval");
    private final WorkItemView item = workItem("SPEC-1", projectId);

    /** API-token principal as produced by the identity module: acts for one project with explicit scopes. */
    record TokenPrincipal(String personaId, UUID tokenProjectId, Set<String> tokenScopes) implements PersonaPrincipal {
        @Override public boolean apiToken() { return true; }
    }

    @BeforeEach
    void setUp() {
        access = new WorkItemAccessService(items, new ProjectAccess(projectRepository, memberships), persona);
        lenient().when(persona.get()).thenReturn(new PersonaView("sarah", "Sarah", null, null));
        lenient().when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        lenient().when(items.get("SPEC-1")).thenReturn(item);
        lenient().when(items.getById(item.id())).thenReturn(item);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void memberCanReadWorkItemOfTheirProject() {
        signIn("sarah", false);
        withMembership("sarah", Set.of(ProjectRole.RE));

        assertThat(access.read("SPEC-1")).isSameAs(item);
        assertThat(access.read(item.id())).isSameAs(item);
    }

    @Test
    void nonMemberGetsNotFoundNotForbidden() {
        signIn("tom", false);
        when(memberships.findByProjectIdAndPersonaId(projectId, "tom")).thenReturn(Optional.empty());
        when(persona.get()).thenReturn(new PersonaView("tom", "Tom", null, null));

        assertThatThrownBy(() -> access.read("SPEC-1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void orgAdminReadsWithoutMembership() {
        signIn("admin", true);
        when(persona.get()).thenReturn(new PersonaView("admin", "Admin", null, null));

        assertThat(access.read("SPEC-1")).isSameAs(item);
    }

    @Test
    void requireRejectsMemberWithoutTheRequiredRole() {
        signIn("sarah", false);
        withMembership("sarah", Set.of(ProjectRole.VIEWER));

        assertThatThrownBy(() -> access.require("SPEC-1", "PO", "BA"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Projektrolle");
    }

    @Test
    void requireAcceptsAnyOfTheListedRoles() {
        signIn("sarah", false);
        withMembership("sarah", Set.of(ProjectRole.QA));

        assertThat(access.require("SPEC-1", "DEV", "QA")).isSameAs(item);
    }

    @Test
    void requireWithoutRolesDeniesEvenMembers() {
        // Fail-closed: a call site that names no role must not open the endpoint to every member.
        signIn("sarah", false);
        withMembership("sarah", Set.of(ProjectRole.PO));

        assertThatThrownBy(() -> access.require("SPEC-1"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void projectAdminPassesAnyRoleRequirement() {
        signIn("sarah", false);
        withMembership("sarah", Set.of(ProjectRole.PROJECT_ADMIN));

        assertThat(access.require("SPEC-1", "QA")).isSameAs(item);
    }

    @Test
    void tokenForAnotherProjectSeesNotFound() {
        // The token check runs before any membership lookup: a token never reaches the project's roles.
        signInAs(new TokenPrincipal("sarah", otherProjectId, Set.of("workflow:trigger")));

        assertThatThrownBy(() -> access.read("SPEC-1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void tokenForTheProjectReadsWhenMemberOfIt() {
        signInAs(new TokenPrincipal("sarah", projectId, Set.of()));
        withMembership("sarah", Set.of(ProjectRole.PO));

        assertThat(access.read("SPEC-1")).isSameAs(item);
    }

    @Test
    void tokenScopeIsEnforced() {
        signInAs(new TokenPrincipal("sarah", projectId, Set.of("spec:read")));

        access.requireTokenScope("spec:read");
        assertThatThrownBy(() -> access.requireTokenScope("workflow:trigger"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("workflow:trigger");
    }

    @Test
    void sessionPrincipalIsNotSubjectToTokenScopes() {
        signIn("sarah", false);

        access.requireTokenScope("workflow:trigger");
    }

    @Test
    void anonymousCallIsDenied() {
        assertThatThrownBy(() -> access.read("SPEC-1"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("anmelden");
    }

    private void signIn(String personaId, boolean admin) {
        var principal = new de.acme.speclab.identity.api.SpeclabPrincipal(
                UUID.nameUUIDFromBytes(personaId.getBytes()), personaId, personaId, admin);
        var authorities = admin
                ? List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN"))
                : List.of(new SimpleGrantedAuthority("ROLE_USER"));
        signInAs(principal, authorities);
    }

    private void signInAs(PersonaPrincipal principal) {
        signInAs(principal, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private void signInAs(PersonaPrincipal principal, List<SimpleGrantedAuthority> authorities) {
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void withMembership(String personaId, Set<ProjectRole> roles) {
        when(memberships.findByProjectIdAndPersonaId(projectId, personaId))
                .thenReturn(Optional.of(new ProjectMembership(projectId, personaId, roles, "MANUAL")));
    }

    private static WorkItemView workItem(String key, UUID projectId) {
        return new WorkItemView(UUID.randomUUID(), projectId, key, "FEATURE", null, null, "Titel", null, null,
                null, null, null, null, null, null, null);
    }
}
