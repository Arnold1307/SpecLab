package de.acme.speclab.subissue.infrastructure;

import de.acme.speclab.subissue.domain.SubIssue;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubIssueRepository extends JpaRepository<SubIssue, UUID> {
    List<SubIssue> findByParentId(UUID parentId);
}
