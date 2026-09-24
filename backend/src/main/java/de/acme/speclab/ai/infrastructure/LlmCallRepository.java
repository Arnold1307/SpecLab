package de.acme.speclab.ai.infrastructure;

import de.acme.speclab.ai.domain.LlmCall;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface LlmCallRepository extends JpaRepository<LlmCall, UUID> {
    List<LlmCall> findTop10ByOrderByCreatedAtDesc();
}
