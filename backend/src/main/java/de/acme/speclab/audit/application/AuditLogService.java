package de.acme.speclab.audit.application;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditTrail;
import de.acme.speclab.audit.domain.AuditLogEntry;
import de.acme.speclab.audit.infrastructure.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditLogService implements AuditTrail {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogs;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    public AuditLogService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    @Override
    @Transactional
    public AuditLogEntry recordEvent(String actorAccountId,
                                                  ActorKind actorKind,
                                                  UUID projectId,
                                                  String action,
                                                  String targetType,
                                                  String targetId,
                                                  Map<String, ?> details) {
        // Transaction-scoped PostgreSQL lock also serializes separate application instances.
        // It remains held until commit, unlike a synchronized Java method.
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(734210001)").getSingleResult();
        String prevHash = auditLogs.findTopByOrderBySeqDesc()
                .map(AuditLogEntry::getHash)
                .orElse(AuditHasher.GENESIS_HASH);

        UUID id = UUID.randomUUID();
        // Truncate to millis so stored timestamp and in-memory hash calculation match exactly
        Instant occurredAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String canonicalDetails = AuditHasher.canonicalJson(details);

        String hash = AuditHasher.computeHash(
                prevHash,
                id,
                occurredAt,
                actorAccountId,
                actorKind != null ? actorKind : ActorKind.SYSTEM,
                projectId,
                action,
                targetType,
                targetId,
                canonicalDetails
        );

        AuditLogEntry entry = new AuditLogEntry(
                id,
                occurredAt,
                actorAccountId,
                actorKind != null ? actorKind : ActorKind.SYSTEM,
                projectId,
                action,
                targetType,
                targetId,
                canonicalDetails,
                prevHash,
                hash
        );

        AuditLogEntry saved = auditLogs.saveAndFlush(entry);
        log.info("Recorded audit event #{} action={} target={}:{} actor={}",
                saved.getSeq(), action, targetType, targetId, actorAccountId);
        return saved;
    }

    @Transactional(readOnly = true)
    public AuditVerificationResult verifyChain() {
        List<AuditLogEntry> entries = auditLogs.findAllByOrderBySeqAsc();
        if (entries.isEmpty()) {
            return AuditVerificationResult.success(0, AuditHasher.GENESIS_HASH);
        }

        String expectedPrevHash = AuditHasher.GENESIS_HASH;

        for (AuditLogEntry entry : entries) {
            if (!entry.getPrevHash().equals(expectedPrevHash)) {
                return AuditVerificationResult.corrupted(
                        entries.size(),
                        entry.getSeq(),
                        "Bruch in der Hash-Kette bei Sequenz #" + entry.getSeq() +
                                ": prev_hash stimmt nicht mit dem Hash des vorherigen Eintrags überein."
                );
            }

            String recomputedHash = AuditHasher.computeHash(
                    entry.getPrevHash(),
                    entry.getId(),
                    entry.getOccurredAt(),
                    entry.getActorAccountId(),
                    entry.getActorKind(),
                    entry.getProjectId(),
                    entry.getAction(),
                    entry.getTargetType(),
                    entry.getTargetId(),
                    entry.getDetails()
            );

            if (!entry.getHash().equals(recomputedHash)) {
                return AuditVerificationResult.corrupted(
                        entries.size(),
                        entry.getSeq(),
                        "Fälschung erkannt bei Sequenz #" + entry.getSeq() +
                                ": Berechneter Hash stimmt nicht mit gespeichertem Hash überein."
                );
            }

            expectedPrevHash = entry.getHash();
        }

        return AuditVerificationResult.success(entries.size(), expectedPrevHash);
    }

    @Transactional(readOnly = true)
    public String getHeadHash() {
        return auditLogs.findTopByOrderBySeqDesc()
                .map(AuditLogEntry::getHash)
                .orElse(AuditHasher.GENESIS_HASH);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntry> findEntries(UUID projectId, String action, Pageable pageable) {
        return auditLogs.search(projectId, action, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLogEntry> findAllForTrace(String targetType, String targetId) {
        return auditLogs.findByTargetTypeAndTargetIdOrderBySeqAsc(targetType, targetId);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntry> findEntries(UUID projectId, String action, Instant from, Instant to, Pageable pageable) {
        return auditLogs.searchPeriod(projectId, action, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLogEntry> findAllForExport() {
        return auditLogs.findAllByOrderBySeqAsc();
    }
}
