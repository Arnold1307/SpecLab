package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.domain.WorkflowTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkflowTemplateRepository extends JpaRepository<WorkflowTemplate, UUID> {
    Optional<WorkflowTemplate> findByTemplateKey(String templateKey);
    boolean existsByTemplateKey(String templateKey);
    List<WorkflowTemplate> findByOrderByCreatedAtDesc();
}
