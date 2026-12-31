package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.domain.SpecQuestion;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpecQuestionRepository extends JpaRepository<SpecQuestion, UUID> {
    List<SpecQuestion> findBySpecVersionIdOrderByCreatedAtAsc(UUID specVersionId);
}
