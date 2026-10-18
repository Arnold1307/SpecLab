package de.acme.speclab.project.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.domain.ProjectRole;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfig.class)
class ProjectRepositoryTest {

    @Autowired ProjectRepository projects;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired ProjectGroupMappingRepository groupMappings;
    @Autowired WorkItemRepository workItems;

    @Test
    void defaultProjectCreatedByMigrationV9() {
        Optional<Project> defaultProj = projects.findByKey("DEFAULT");
        assertThat(defaultProj).isPresent();
        assertThat(defaultProj.get().getName()).isEqualTo("Standardprojekt");
        assertThat(defaultProj.get().isArchived()).isFalse();

        // Default memberships were populated for existing personas (e.g., admin, lena)
        List<ProjectMembership> defaultMembers = memberships.findByProjectId(defaultProj.get().getId());
        assertThat(defaultMembers).isNotEmpty();
    }

    @Test
    void createsAndFindsProjectByKey() {
        Project p = new Project("TESTPROJ", "Test Projekt", "Ein Test", "standard-approval");
        projects.saveAndFlush(p);

        Optional<Project> found = projects.findByKey("TESTPROJ");
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Test Projekt");
        assertThat(found.get().getDescription()).isEqualTo("Ein Test");
        assertThat(found.get().getDefaultWorkflowTemplate()).isEqualTo("standard-approval");
        assertThat(found.get().isArchived()).isFalse();
    }

    @Test
    void uniqueKeyConstraintEnforced() {
        Project p1 = new Project("DUPL", "Erstes Projekt", null, "standard-approval");
        projects.saveAndFlush(p1);

        Project p2 = new Project("DUPL", "Zweites Projekt", null, "standard-approval");
        assertThatThrownBy(() -> projects.saveAndFlush(p2))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void savesAndReadsProjectMembershipWithRoleSet() {
        Project p = projects.saveAndFlush(new Project("MEMBPROJ", "Memberships", null, "standard-approval"));

        // 'lena' is seeded in V1
        ProjectMembership m = new ProjectMembership(p.getId(), "lena", Set.of(ProjectRole.PO, ProjectRole.VIEWER), "MANUAL");
        memberships.saveAndFlush(m);

        Optional<ProjectMembership> found = memberships.findByProjectIdAndPersonaId(p.getId(), "lena");
        assertThat(found).isPresent();
        assertThat(found.get().getRoles()).containsExactlyInAnyOrder(ProjectRole.PO, ProjectRole.VIEWER);
        assertThat(found.get().hasRole(ProjectRole.PO)).isTrue();
        assertThat(found.get().hasRole(ProjectRole.DEV)).isFalse();
    }

    @Test
    void savesAndReadsProjectGroupMapping() {
        Project p = projects.saveAndFlush(new Project("IDPPROJ", "IdP Projekt", null, "standard-approval"));

        ProjectGroupMapping mapping = new ProjectGroupMapping(p.getId(), "AAD-DEV-TEAM", Set.of(ProjectRole.DEV, ProjectRole.VIEWER));
        groupMappings.saveAndFlush(mapping);

        List<ProjectGroupMapping> matches = groupMappings.findByIdpGroupIn(List.of("AAD-DEV-TEAM", "OTHER-GROUP"));
        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getRoles()).contains(ProjectRole.DEV);
    }

    @Test
    void workItemsAreAssociatedWithDefaultProject() {
        WorkItem item = workItems.saveAndFlush(
                WorkItem.fromTicket("PROJ-9999", "Titel", "Desc", "FEATURE", "HIGH", "chg", "lena")
        );

        assertThat(item.getProjectId()).isEqualTo(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    }
}
