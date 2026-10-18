package de.acme.speclab.ai.infrastructure;

import de.acme.speclab.ai.domain.LlmCall;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LlmCallRepository extends JpaRepository<LlmCall, UUID> {
    List<LlmCall> findTop10ByOrderByCreatedAtDesc();

    @Modifying
    @Query("UPDATE LlmCall c SET c.promptText = :purgedMarker, c.responseText = :purgedMarker WHERE c.createdAt < :threshold AND ((c.promptText IS NOT NULL AND c.promptText <> :purgedMarker) OR (c.responseText IS NOT NULL AND c.responseText <> :purgedMarker))")
    int purgePromptsOlderThan(@Param("threshold") Instant threshold, @Param("purgedMarker") String purgedMarker);
}
