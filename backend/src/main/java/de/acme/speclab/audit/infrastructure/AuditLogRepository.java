package de.acme.speclab.audit.infrastructure;

import de.acme.speclab.audit.domain.AuditLogEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long> {

    Optional<AuditLogEntry> findTopByOrderBySeqDesc();

    Page<AuditLogEntry> findAllByOrderBySeqDesc(Pageable pageable);

    @Query("SELECT a FROM AuditLogEntry a WHERE (:projectId IS NULL OR a.projectId = :projectId) " +
           "AND (:action IS NULL OR a.action = :action) " +
           "ORDER BY a.seq DESC")
    Page<AuditLogEntry> search(@Param("projectId") UUID projectId,
                               @Param("action") String action,
                               Pageable pageable);

    List<AuditLogEntry> findAllByOrderBySeqAsc();

    List<AuditLogEntry> findByTargetTypeAndTargetIdOrderBySeqAsc(String targetType, String targetId);
}
