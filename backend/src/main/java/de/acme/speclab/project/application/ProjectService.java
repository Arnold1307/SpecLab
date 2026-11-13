package de.acme.speclab.project.application;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.Projects;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.infrastructure.ProjectGroupMappingRepository;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// identity.GoldenPathSeedRunner legt die Standard-Projektmitgliedschaft an (findById,
// addOrUpdateMembership). Das öffentliche Projects-Interface deckt das nicht ab; statt das
// ganze project.application-Package zu öffnen, wird nur diese Klasse per @NamedInterface
// freigegeben, wie bei StageService (Spring Modulith 2.1+).
@NamedInterface
@Service
@Transactional
public class ProjectService implements Projects {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;
    private final ProjectGroupMappingRepository groupMappings;
    private final Personas personas;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectRepository projects,
                          ProjectMembershipRepository memberships,
                          ProjectGroupMappingRepository groupMappings,
                          Personas personas) {
        this(projects, memberships, groupMappings, personas, null);
    }

    @Autowired
    public ProjectService(ProjectRepository projects,
                          ProjectMembershipRepository memberships,
                          ProjectGroupMappingRepository groupMappings,
                          Personas personas,
                          ApplicationEventPublisher events) {
        this.projects = projects;
        this.memberships = memberships;
        this.groupMappings = groupMappings;
        this.personas = personas;
        this.events = events;
    }

    public Project createProject(String key, String name, String description,
                                 String defaultWorkflowTemplate, String creatorPersonaId) {
        if (key == null || key.isBlank()) {
            throw new DomainRuleViolation("Project key cannot be empty");
        }
        String normalizedKey = key.trim().toUpperCase(Locale.ROOT);
        if (projects.existsByKey(normalizedKey)) {
            throw new DomainRuleViolation("Project with key '" + normalizedKey + "' already exists");
        }
        Project project = new Project(UUID.randomUUID(), normalizedKey, name, description,
                defaultWorkflowTemplate);
        Project saved = projects.save(project);

        // Creator gets PROJECT_ADMIN and DEV roles by default
        addOrUpdateMembership(saved.getId(), creatorPersonaId,
                EnumSet.of(ProjectRole.PROJECT_ADMIN, ProjectRole.DEV), "MANUAL");

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    creatorPersonaId != null ? creatorPersonaId : "system",
                    ActorKind.USER,
                    saved.getId(),
                    "PROJECT_CREATED",
                    "PROJECT",
                    saved.getId().toString(),
                    Map.of("key", saved.getKey())
            ));
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<Project> findById(UUID id) {
        return projects.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Project> findByKey(String key) {
        return projects.findByKey(key != null ? key.trim().toUpperCase(Locale.ROOT) : "");
    }

    @Transactional(readOnly = true)
    public List<Project> listProjectsForPersona(String personaId, boolean isOrgAdmin) {
        if (isOrgAdmin) {
            return projects.findAllByArchivedFalse().stream()
                    .sorted(Comparator.comparing(Project::getName))
                    .toList();
        }
        List<ProjectMembership> userMemberships = memberships.findByPersonaId(personaId);
        List<UUID> projectIds = userMemberships.stream()
                .map(ProjectMembership::getProjectId)
                .toList();
        if (projectIds.isEmpty()) {
            return List.of();
        }
        return projects.findAllById(projectIds).stream()
                .filter(p -> !p.isArchived())
                .sorted(Comparator.comparing(Project::getName))
                .toList();
    }

    public void addOrUpdateMembership(UUID projectId, String personaId, Set<ProjectRole> roles, String source) {
        if (projectId == null || personaId == null || personaId.isBlank()) {
            throw new DomainRuleViolation("Project and persona must be specified");
        }
        // persona_id is a foreign key; reject unknown ids here instead of failing the insert with a 500
        if (personas.find(personaId).isEmpty()) {
            throw new DomainRuleViolation("Unbekannte Persona: " + personaId);
        }
        Optional<ProjectMembership> existing = memberships.findByProjectIdAndPersonaId(projectId, personaId);
        if (existing.isPresent()) {
            ProjectMembership m = existing.get();
            m.setRoles(roles);
            if (source != null) {
                m.setSource(source);
            }
            memberships.save(m);
        } else {
            ProjectMembership m = new ProjectMembership(projectId, personaId, roles, source != null ? source : "MANUAL");
            memberships.save(m);
        }

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    personaId,
                    ActorKind.USER,
                    projectId,
                    "PROJECT_MEMBER_UPDATED",
                    "PROJECT_MEMBERSHIP",
                    personaId,
                    Map.of("roles", roles.toString(), "source", source != null ? source : "MANUAL")
            ));
        }
    }

    /**
     * Adds a member by name and e-mail. A persona with the same e-mail is reused; otherwise a new persona
     * is created (role DEV, the functional role can be changed later). Returns the persona id.
     */
    public String addMemberByContact(UUID projectId, String name, String email, Set<ProjectRole> roles) {
        if (name == null || name.isBlank()) {
            throw new DomainRuleViolation("Name ist erforderlich");
        }
        if (email == null || !EMAIL.matcher(email.trim()).matches()) {
            throw new DomainRuleViolation("Gültige E-Mail-Adresse erforderlich");
        }
        PersonaView persona = personas.registerMember(name, email, Role.DEV);
        addOrUpdateMembership(projectId, persona.id(), roles, "MANUAL");
        return persona.id();
    }

    public void removeMembership(UUID projectId, String personaId) {
        if (projectId != null && personaId != null) {
            memberships.deleteByProjectIdAndPersonaId(projectId, personaId);

            if (events != null) {
                events.publishEvent(new AuditEvent(
                        personaId,
                        ActorKind.USER,
                        projectId,
                        "PROJECT_MEMBER_REMOVED",
                        "PROJECT_MEMBERSHIP",
                        personaId,
                        Map.of()
                ));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectMembership> getMemberships(UUID projectId) {
        return projectId == null ? List.of() : memberships.findByProjectId(projectId);
    }

    @Transactional(readOnly = true)
    public Optional<ProjectMembership> getMembership(UUID projectId, String personaId) {
        if (projectId == null || personaId == null) {
            return Optional.empty();
        }
        return memberships.findByProjectIdAndPersonaId(projectId, personaId);
    }

    @Override
    public void syncIdpGroups(String personaId, Set<String> idpGroups) {
        if (personaId == null || personaId.isBlank()) {
            return;
        }

        // 1. Find all group mappings matching the supplied IdP groups
        List<ProjectGroupMapping> matchedMappings = (idpGroups == null || idpGroups.isEmpty())
                ? List.of()
                : groupMappings.findByIdpGroupIn(idpGroups);

        // Group roles by projectId
        Map<UUID, Set<ProjectRole>> rolesByProject = new HashMap<>();
        for (ProjectGroupMapping mapping : matchedMappings) {
            rolesByProject.computeIfAbsent(mapping.getProjectId(), k -> EnumSet.noneOf(ProjectRole.class))
                    .addAll(mapping.getRoles());
        }

        // 2. Load existing memberships for this persona
        List<ProjectMembership> existing = memberships.findByPersonaId(personaId);
        Map<UUID, ProjectMembership> existingByProject = existing.stream()
                .collect(Collectors.toMap(ProjectMembership::getProjectId, m -> m, (a, b) -> a));

        // 3. For any existing membership with source=GROUP that is no longer in rolesByProject: delete
        for (ProjectMembership m : existing) {
            if ("GROUP".equalsIgnoreCase(m.getSource()) && !rolesByProject.containsKey(m.getProjectId())) {
                memberships.delete(m);
            }
        }

        // 4. For projects that have roles from IdP groups:
        for (Map.Entry<UUID, Set<ProjectRole>> entry : rolesByProject.entrySet()) {
            UUID projectId = entry.getKey();
            Set<ProjectRole> groupRoles = entry.getValue();

            ProjectMembership current = existingByProject.get(projectId);
            if (current != null) {
                // If membership is MANUAL, retain it, but can merge or leave manual untouched.
                // If membership is GROUP, update roles.
                if ("GROUP".equalsIgnoreCase(current.getSource())) {
                    current.setRoles(groupRoles);
                    memberships.save(current);
                }
            } else {
                ProjectMembership newMembership = new ProjectMembership(projectId, personaId, groupRoles, "GROUP");
                memberships.save(newMembership);
            }
        }
    }

    public void addOrUpdateGroupMapping(UUID projectId, String idpGroup, Set<ProjectRole> roles) {
        if (projectId == null || idpGroup == null || idpGroup.isBlank()) {
            throw new DomainRuleViolation("Project ID and IdP group must not be null/blank");
        }
        Optional<ProjectGroupMapping> existing = groupMappings.findByProjectIdAndIdpGroup(projectId, idpGroup.trim());
        if (existing.isPresent()) {
            ProjectGroupMapping mapping = existing.get();
            mapping.setRoles(roles);
            groupMappings.save(mapping);
        } else {
            ProjectGroupMapping mapping = new ProjectGroupMapping(projectId, idpGroup.trim(), roles);
            groupMappings.save(mapping);
        }

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    "system",
                    ActorKind.SYSTEM,
                    projectId,
                    "PROJECT_MAPPING_UPDATED",
                    "PROJECT_GROUP_MAPPING",
                    idpGroup.trim(),
                    Map.of("roles", roles.toString())
            ));
        }
    }

    public void removeGroupMapping(UUID projectId, String idpGroup) {
        if (projectId != null && idpGroup != null) {
            groupMappings.deleteByProjectIdAndIdpGroup(projectId, idpGroup.trim());

            if (events != null) {
                events.publishEvent(new AuditEvent(
                        "system",
                        ActorKind.SYSTEM,
                        projectId,
                        "PROJECT_MAPPING_REMOVED",
                        "PROJECT_GROUP_MAPPING",
                        idpGroup.trim(),
                        Map.of()
                ));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectGroupMapping> getGroupMappings(UUID projectId) {
        return projectId == null ? List.of() : groupMappings.findByProjectId(projectId);
    }
}
