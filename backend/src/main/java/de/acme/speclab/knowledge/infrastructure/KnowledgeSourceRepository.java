package de.acme.speclab.knowledge.infrastructure;

import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.domain.KnowledgeStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeSourceRepository extends JpaRepository<KnowledgeSource, UUID> {
    List<KnowledgeSource> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<KnowledgeSource> findByProjectIdAndStatusOrderByCreatedAtDesc(UUID projectId, KnowledgeStatus status);
    Optional<KnowledgeSource> findByIdAndProjectId(UUID id, UUID projectId);
    List<KnowledgeSource> findByProjectIdAndKindOrderByCreatedAtDesc(UUID projectId, KnowledgeKind kind);
    List<KnowledgeSource> findByProjectIdAndStatusAndKindOrderByCreatedAtDesc(UUID projectId, KnowledgeStatus status, KnowledgeKind kind);
    boolean existsByOriginReleaseId(UUID releaseId);
    Optional<KnowledgeSource> findFirstByProjectIdAndStatusAndTitleAndOriginWorkItemId(
            UUID projectId, KnowledgeStatus status, String title, UUID originWorkItemId);
    List<KnowledgeSource> findByProjectIdAndIdIn(UUID projectId, java.util.Collection<UUID> ids);
    boolean existsByProjectIdAndStatusAndTitleAndOriginWorkItemId(UUID projectId, KnowledgeStatus status, String title,
                                                                  UUID originWorkItemId);
}
