package de.acme.speclab.audit.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.domain.AuditLogEntry;
import de.acme.speclab.audit.infrastructure.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
class AuditLogServiceTest {

    private static final UUID DEFAULT_PROJECT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    AuditLogService auditLogService;

    @Autowired
    AuditLogRepository auditLogRepo;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void cleanUp() {
        jdbc.execute("DELETE FROM audit_log");
    }

    @Test
    void recordEventsAndVerifyIntactChain() {
        AuditLogEntry e1 = auditLogService.recordEvent(
                "lena",
                ActorKind.USER,
                DEFAULT_PROJECT_ID,
                "PROJECT_CREATED",
                "PROJECT",
                DEFAULT_PROJECT_ID.toString(),
                Map.of("name", "Project Alpha")
        );
        assertThat(e1.getPrevHash()).isEqualTo(AuditHasher.GENESIS_HASH);

        AuditLogEntry e2 = auditLogService.recordEvent(
                "tom",
                ActorKind.USER,
                DEFAULT_PROJECT_ID,
                "SPEC_SUBMITTED",
                "SPEC",
                "spec-v1",
                Map.of("version", 1)
        );
        assertThat(e2.getPrevHash()).isEqualTo(e1.getHash());

        AuditLogEntry e3 = auditLogService.recordEvent(
                "sara",
                ActorKind.USER,
                DEFAULT_PROJECT_ID,
                "GATE_APPROVED",
                "GATE",
                "gate-1",
                Map.of("decision", "APPROVED")
        );
        assertThat(e3.getPrevHash()).isEqualTo(e2.getHash());

        AuditVerificationResult result = auditLogService.verifyChain();
        assertThat(result.valid()).isTrue();
        assertThat(result.totalEntries()).isEqualTo(3);
        assertThat(result.firstCorruptedSeq()).isNull();
        assertThat(result.headHash()).isEqualTo(e3.getHash());
    }

    @Test
    void directDatabaseModificationDetectedAtExactSeq() {
        AuditLogEntry e1 = auditLogService.recordEvent(
                "admin",
                ActorKind.USER,
                DEFAULT_PROJECT_ID,
                "LOGIN_SUCCESS",
                "SESSION",
                "sess-1",
                Map.of("ip", "10.0.0.1")
        );

        AuditLogEntry e2 = auditLogService.recordEvent(
                "tom",
                ActorKind.USER,
                DEFAULT_PROJECT_ID,
                "TOKEN_CREATED",
                "API_TOKEN",
                "slk_123",
                Map.of("scopes", "spec:read")
        );

        AuditLogEntry e3 = auditLogService.recordEvent(
                "system",
                ActorKind.SYSTEM,
                DEFAULT_PROJECT_ID,
                "RETENTION_RUN",
                "SYSTEM",
                "job-1",
                Map.of("pruned", 10)
        );

        // Tamper with e2 directly in Postgres
        jdbc.update("UPDATE audit_log SET action = 'MALICIOUS_EDIT' WHERE seq = ?", e2.getSeq());

        AuditVerificationResult result = auditLogService.verifyChain();
        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedSeq()).isEqualTo(e2.getSeq());
        assertThat(result.message()).contains("Fälschung erkannt bei Sequenz #" + e2.getSeq());
    }

    @Test
    void deletedRecordCausesChainBreakAtSubsequentSeq() {
        AuditLogEntry e1 = auditLogService.recordEvent("user1", ActorKind.USER, DEFAULT_PROJECT_ID, "ACT1", "T", "1", Map.of());
        AuditLogEntry e2 = auditLogService.recordEvent("user2", ActorKind.USER, DEFAULT_PROJECT_ID, "ACT2", "T", "2", Map.of());
        AuditLogEntry e3 = auditLogService.recordEvent("user3", ActorKind.USER, DEFAULT_PROJECT_ID, "ACT3", "T", "3", Map.of());

        // Delete e2
        jdbc.update("DELETE FROM audit_log WHERE seq = ?", e2.getSeq());

        AuditVerificationResult result = auditLogService.verifyChain();
        assertThat(result.valid()).isFalse();
        // e3's prev_hash points to e2's hash, but e1 is the predecessor now
        assertThat(result.firstCorruptedSeq()).isEqualTo(e3.getSeq());
        assertThat(result.message()).contains("Bruch in der Hash-Kette bei Sequenz #" + e3.getSeq());
    }

    @Test
    void concurrentTransactionsMaintainOneChain() throws Exception {
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new java.util.concurrent.CountDownLatch(1);
            var futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 12; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    start.await();
                    auditLogService.recordEvent("system", ActorKind.SYSTEM, null, "CONCURRENT", "TEST",
                            Integer.toString(index), Map.of());
                    return null;
                }));
            }
            start.countDown();
            for (var future : futures) future.get(20, java.util.concurrent.TimeUnit.SECONDS);
        }
        var result = auditLogService.verifyChain();
        assertThat(result.valid()).isTrue();
        assertThat(result.totalEntries()).isEqualTo(12);
    }
}
