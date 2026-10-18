package de.acme.speclab.audit.infrastructure;

import de.acme.speclab.audit.domain.AuditLogEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditLogRepository extends Repository<AuditLogEntry, Long> {
    AuditLogEntry saveAndFlush(AuditLogEntry entry);

    Optional<AuditLogEntry> findTopByOrderBySeqDesc();

    Page<AuditLogEntry> findAllByOrderBySeqDesc(Pageable pageable);

    @Query("SELECT a FROM AuditLogEntry a WHERE (:projectId IS NULL OR a.projectId = :projectId) " +
           "AND (:action IS NULL OR a.action = :action) " +
           "ORDER BY a.seq DESC")
    Page<AuditLogEntry> search(@Param("projectId") UUID projectId,
                               @Param("action") String action,
                               Pageable pageable);

    List<AuditLogEntry> findAllByOrderBySeqAsc();

    @Query("SELECT a FROM AuditLogEntry a WHERE (:projectId IS NULL OR a.projectId = :projectId) " +
            "AND (:action IS NULL OR a.action = :action) " +
            "AND a.occurredAt >= COALESCE(:from, a.occurredAt) " +
            "AND a.occurredAt <= COALESCE(:to, a.occurredAt) ORDER BY a.seq DESC")
    Page<AuditLogEntry> searchPeriod(@Param("projectId") UUID projectId, @Param("action") String action,
            @Param("from") java.time.Instant from, @Param("to") java.time.Instant to, Pageable pageable);

    List<AuditLogEntry> findByTargetTypeAndTargetIdOrderBySeqAsc(String targetType, String targetId);
}
