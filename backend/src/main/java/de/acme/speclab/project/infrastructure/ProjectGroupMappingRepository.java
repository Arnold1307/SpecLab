package de.acme.speclab.project.infrastructure;

import de.acme.speclab.project.domain.ProjectGroupMapping;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectGroupMappingRepository extends JpaRepository<ProjectGroupMapping, UUID> {

    List<ProjectGroupMapping> findByProjectId(UUID projectId);

    List<ProjectGroupMapping> findByIdpGroupIn(Collection<String> idpGroups);

    Optional<ProjectGroupMapping> findByProjectIdAndIdpGroup(UUID projectId, String idpGroup);

    void deleteByProjectIdAndIdpGroup(UUID projectId, String idpGroup);
}
