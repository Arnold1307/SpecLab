package de.acme.speclab.review.infrastructure;

import de.acme.speclab.review.domain.ReviewComment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ReviewCommentRepository extends JpaRepository<ReviewComment, UUID> {
    List<ReviewComment> findBySpecVersionIdOrderByCreatedAtAsc(UUID specVersionId);
}
