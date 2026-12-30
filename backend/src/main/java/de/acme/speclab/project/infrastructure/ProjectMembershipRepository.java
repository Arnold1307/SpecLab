package de.acme.speclab.project.infrastructure;

import de.acme.speclab.project.domain.ProjectMembership;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectMembershipRepository extends JpaRepository<ProjectMembership, UUID> {

    List<ProjectMembership> findByProjectId(UUID projectId);

    List<ProjectMembership> findByPersonaId(String personaId);

    Optional<ProjectMembership> findByProjectIdAndPersonaId(UUID projectId, String personaId);

    void deleteByProjectIdAndPersonaId(UUID projectId, String personaId);
}
