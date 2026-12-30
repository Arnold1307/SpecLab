package de.acme.speclab.project.application;

import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.NotFoundException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectAccessTest {

    @Mock ProjectRepository projects;
    @Mock ProjectMembershipRepository memberships;

    private ProjectAccess access;

    private final UUID projectId = UUID.randomUUID();
    private final Project project = new Project(projectId, "SECRET", "Secret Project", null, "standard-approval");

    @BeforeEach
    void setUp() {
        access = new ProjectAccess(projects, memberships);
    }

    @Test
    void memberCanAccessProject() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(memberships.findByProjectIdAndPersonaId(projectId, "sarah"))
                .thenReturn(Optional.of(new ProjectMembership(projectId, "sarah", Set.of(ProjectRole.RE), "MANUAL")));

        assertThat(access.canAccess(projectId, "sarah", false)).isTrue();
        // checkAccess succeeds without exception
        access.checkAccess(projectId, "sarah", false);
    }

    @Test
    void orgAdminCanAccessAnyProjectEvenWithoutExplicitMembership() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));

        assertThat(access.canAccess(projectId, "admin", true)).isTrue();
        access.checkAccess(projectId, "admin", true);
    }

    @Test
    void nonMemberReceivesNotFoundExceptionToPreventEnumeration() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(memberships.findByProjectIdAndPersonaId(projectId, "tom")).thenReturn(Optional.empty());

        assertThat(access.canAccess(projectId, "tom", false)).isFalse();
        assertThatThrownBy(() -> access.checkAccess(projectId, "tom", false))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Projekt nicht gefunden");
    }

    @Test
    void nonExistentProjectThrowsNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        when(projects.findById(unknownId)).thenReturn(Optional.empty());

        assertThat(access.canAccess(unknownId, "sarah", false)).isFalse();
        assertThatThrownBy(() -> access.checkAccess(unknownId, "sarah", false))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void checkAccessByKeyEnforcesAntiEnumeration() {
        when(projects.findByKey("SECRET")).thenReturn(Optional.of(project));
        when(memberships.findByProjectIdAndPersonaId(projectId, "tom")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.checkAccess("SECRET", "tom", false))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Projekt nicht gefunden");
    }

    @Test
    void hasRoleVerifiesProjectScopedRole() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(memberships.findByProjectIdAndPersonaId(projectId, "paul"))
                .thenReturn(Optional.of(new ProjectMembership(projectId, "paul", Set.of(ProjectRole.VIEWER), "MANUAL")));

        assertThat(access.hasRole(projectId, "paul", ProjectRole.VIEWER, false)).isTrue();
        // Even if Paul might be PO somewhere else, in this project he is only VIEWER
        assertThat(access.hasRole(projectId, "paul", ProjectRole.PO, false)).isFalse();
    }
}
