package de.acme.speclab.archive.infrastructure;

import de.acme.speclab.archive.domain.ChangelogEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface ChangelogRepository extends JpaRepository<ChangelogEntry, UUID> {
    @Query("select c from ChangelogEntry c left join fetch c.changedBy join fetch c.specVersion where c.specVersion.id = :specVersionId order by c.changedAt desc")
    List<ChangelogEntry> findBySpecVersionIdOrderByChangedAtDesc(@Param("specVersionId") UUID specVersionId);
}
