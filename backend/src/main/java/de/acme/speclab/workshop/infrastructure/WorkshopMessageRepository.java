package de.acme.speclab.workshop.infrastructure;
import de.acme.speclab.workshop.domain.WorkshopMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface WorkshopMessageRepository extends JpaRepository<WorkshopMessage, UUID> {
    List<WorkshopMessage> findBySessionIdOrderBySeqAsc(UUID sessionId);
    Optional<WorkshopMessage> findTopBySessionIdOrderBySeqDesc(UUID sessionId);

    /** Atomar: nur der erste Aufruf markiert die Frage als beantwortet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update WorkshopMessage m set m.answered = true where m.id = :id and m.answered = false and m.sender = 'AI'")
    int claimAnswer(@Param("id") UUID id);
}
