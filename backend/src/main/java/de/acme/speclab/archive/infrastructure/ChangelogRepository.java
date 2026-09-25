package de.acme.speclab.archive.infrastructure;

import de.acme.speclab.archive.domain.ChangelogEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface ChangelogRepository extends JpaRepository<ChangelogEntry, UUID> {
    List<ChangelogEntry> findBySpecVersionIdOrderByChangedAtDesc(UUID specVersionId);
}
