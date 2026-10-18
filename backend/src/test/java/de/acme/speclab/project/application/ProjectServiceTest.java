package de.acme.speclab.project.application;

import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.infrastructure.ProjectGroupMappingRepository;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock ProjectRepository projects;
    @Mock ProjectMembershipRepository memberships;
    @Mock ProjectGroupMappingRepository groupMappings;
    @Mock Personas personas;

    private ProjectService service;

    @BeforeEach
    void setUp() {
        service = new ProjectService(projects, memberships, groupMappings, personas);
    }

    @Test
    void addingMembershipForUnknownPersonaIsRejectedBeforeInsert() {
        UUID projectId = UUID.randomUUID();
        when(personas.find("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addOrUpdateMembership(projectId, "ghost", Set.of(ProjectRole.DEV), "MANUAL"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Unbekannte Persona: ghost");
        verify(memberships, never()).save(any());
    }

    @Test
    void addMemberByContactRegistersPersonaAndAddsMembership() {
        UUID projectId = UUID.randomUUID();
        PersonaView max = new PersonaView("max-mustermann-3f9a2c", "Max Mustermann", Role.DEV, "#64748b");
        when(personas.registerMember("Max Mustermann", "max@acme.de", Role.DEV)).thenReturn(max);
        when(personas.find(max.id())).thenReturn(Optional.of(max));

        String personaId = service.addMemberByContact(projectId, "Max Mustermann", "max@acme.de", Set.of(ProjectRole.DEV));

        assertThat(personaId).isEqualTo("max-mustermann-3f9a2c");
        ArgumentCaptor<ProjectMembership> captor = ArgumentCaptor.forClass(ProjectMembership.class);
        verify(memberships).save(captor.capture());
        assertThat(captor.getValue().getPersonaId()).isEqualTo("max-mustermann-3f9a2c");
        assertThat(captor.getValue().hasRole(ProjectRole.DEV)).isTrue();
    }

    @Test
    void addMemberByContactRejectsInvalidEmailAndBlankName() {
        UUID projectId = UUID.randomUUID();

        assertThatThrownBy(() -> service.addMemberByContact(projectId, "Max", "kein-at", Set.of(ProjectRole.DEV)))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("E-Mail");
        assertThatThrownBy(() -> service.addMemberByContact(projectId, " ", "max@acme.de", Set.of(ProjectRole.DEV)))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Name");
        verify(personas, never()).registerMember(any(), any(), any());
    }

    @Test
    void createProjectAssignsCreatorAsProjectAdmin() {
        when(personas.find("sarah")).thenReturn(Optional.of(new PersonaView("sarah", "Sarah", Role.PO, "#000000")));
        when(projects.existsByKey("PROJA")).thenReturn(false);
        when(projects.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

        Project p = service.createProject("PROJA", "Project Alpha", "Description", "standard-approval", "sarah");

        assertThat(p.getKey()).isEqualTo("PROJA");
        verify(projects).save(any(Project.class));

        ArgumentCaptor<ProjectMembership> captor = ArgumentCaptor.forClass(ProjectMembership.class);
        verify(memberships).save(captor.capture());
        ProjectMembership m = captor.getValue();
        assertThat(m.getProjectId()).isEqualTo(p.getId());
        assertThat(m.getPersonaId()).isEqualTo("sarah");
        assertThat(m.hasRole(ProjectRole.PROJECT_ADMIN)).isTrue();
    }

    @Test
    void createProjectRejectsDuplicateKey() {
        when(projects.existsByKey("DUPL")).thenReturn(true);

        assertThatThrownBy(() -> service.createProject("DUPL", "Name", null, "standard-approval", "sarah"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void listProjectsForPersonaReturnsOnlyActiveMembershipsUnlessAdmin() {
        Project p1 = new Project(UUID.randomUUID(), "P1", "Project 1", null, "standard-approval");
        Project p2 = new Project(UUID.randomUUID(), "P2", "Project 2", null, "standard-approval");
        Project p3 = new Project(UUID.randomUUID(), "P3", "Project 3", null, "standard-approval");

        // Normal user
        ProjectMembership m1 = new ProjectMembership(p1.getId(), "paul", Set.of(ProjectRole.PO), "MANUAL");
        when(memberships.findByPersonaId("paul")).thenReturn(List.of(m1));
        when(projects.findAllById(List.of(p1.getId()))).thenReturn(List.of(p1));

        List<Project> paulProjects = service.listProjectsForPersona("paul", false);
        assertThat(paulProjects).containsExactly(p1);

        // Org Admin
        when(projects.findAllByArchivedFalse()).thenReturn(List.of(p1, p2, p3));
        List<Project> adminProjects = service.listProjectsForPersona("admin", true);
        assertThat(adminProjects).containsExactly(p1, p2, p3);
    }

    @Test
    void syncIdpGroupsAssignsAndUpdatesGroupMemberships() {
        UUID proj1Id = UUID.randomUUID();
        UUID proj2Id = UUID.randomUUID();

        // IdP groups: "AAD-PO-GROUP" and "AAD-DEV-GROUP"
        ProjectGroupMapping mapping1 = new ProjectGroupMapping(proj1Id, "AAD-PO-GROUP", Set.of(ProjectRole.PO, ProjectRole.VIEWER));
        ProjectGroupMapping mapping2 = new ProjectGroupMapping(proj1Id, "AAD-DEV-GROUP", Set.of(ProjectRole.DEV));
        ProjectGroupMapping mapping3 = new ProjectGroupMapping(proj2Id, "AAD-PO-GROUP", Set.of(ProjectRole.PO));

        when(groupMappings.findByIdpGroupIn(Set.of("AAD-PO-GROUP", "AAD-DEV-GROUP")))
                .thenReturn(List.of(mapping1, mapping2, mapping3));

        // Existing memberships for user
        UUID oldProjId = UUID.randomUUID();
        ProjectMembership existingManual = new ProjectMembership(oldProjId, "user1", Set.of(ProjectRole.RE), "MANUAL");
        ProjectMembership existingObsoleteGroup = new ProjectMembership(oldProjId, "user1", Set.of(ProjectRole.VIEWER), "GROUP");
        when(memberships.findByPersonaId("user1"))
                .thenReturn(List.of(existingManual, existingObsoleteGroup));

        service.syncIdpGroups("user1", Set.of("AAD-PO-GROUP", "AAD-DEV-GROUP"));

        // Obsolete GROUP membership should be deleted
        verify(memberships).delete(existingObsoleteGroup);
        // Manual membership should NOT be deleted
        verify(memberships, never()).delete(existingManual);

        // New/updated memberships should be saved:
        ArgumentCaptor<ProjectMembership> captor = ArgumentCaptor.forClass(ProjectMembership.class);
        verify(memberships, atLeastOnce()).save(captor.capture());

        List<ProjectMembership> saved = captor.getAllValues();
        ProjectMembership savedProj1 = saved.stream().filter(m -> m.getProjectId().equals(proj1Id)).findFirst().orElseThrow();
        assertThat(savedProj1.getRoles()).contains(ProjectRole.PO, ProjectRole.VIEWER, ProjectRole.DEV);
        assertThat(savedProj1.getSource()).isEqualTo("GROUP");

        ProjectMembership savedProj2 = saved.stream().filter(m -> m.getProjectId().equals(proj2Id)).findFirst().orElseThrow();
        assertThat(savedProj2.getRoles()).contains(ProjectRole.PO);
    }
}
