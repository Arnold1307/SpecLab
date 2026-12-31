package de.acme.speclab.release.infrastructure;

import de.acme.speclab.release.domain.Release;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReleaseRepository extends JpaRepository<Release, UUID> {
    Optional<Release> findByWorkItemId(UUID workItemId);
    Optional<Release> findFirstByMergeCommitShaOrderByReleasedAtDesc(String mergeCommitSha);
    List<Release> findByStatusOrderByReleasedAtDesc(Release.Status status);
}
