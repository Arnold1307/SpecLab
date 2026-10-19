package de.acme.speclab.knowledge.infrastructure;

import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeSourceRepository extends JpaRepository<KnowledgeSource, UUID> {
    List<KnowledgeSource> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    Optional<KnowledgeSource> findByIdAndProjectId(UUID id, UUID projectId);
    List<KnowledgeSource> findByProjectIdAndKindOrderByCreatedAtDesc(UUID projectId, KnowledgeKind kind);
    boolean existsByOriginReleaseId(UUID releaseId);
}
