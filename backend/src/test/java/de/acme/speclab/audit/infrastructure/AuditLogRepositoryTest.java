package de.acme.speclab.audit.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.audit.domain.ActorKind;
import de.acme.speclab.audit.domain.AuditLogEntry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(TestcontainersConfig.class)
class AuditLogRepositoryTest {

    @Autowired
    AuditLogRepository auditLogs;

    @Test
    void persistAndRetrieveAuditLogEntry() {
        AuditLogEntry entry = new AuditLogEntry(
                UUID.randomUUID(),
                Instant.now(),
                "tom",
                ActorKind.USER,
                null,
                "AUTH_LOGIN_SUCCESS",
                "SESSION",
                "session-123",
                "{\"ip\":\"127.0.0.1\"}",
                "0000000000000000000000000000000000000000000000000000000000000000",
                "a1b2c3d4e5f60000000000000000000000000000000000000000000000000000"
        );

        AuditLogEntry saved = auditLogs.saveAndFlush(entry);
        assertThat(saved.getSeq()).isNotNull();
        assertThat(saved.getSeq()).isGreaterThan(0L);

        Optional<AuditLogEntry> top = auditLogs.findTopByOrderBySeqDesc();
        assertThat(top).isPresent();
        assertThat(top.get().getAction()).isEqualTo("AUTH_LOGIN_SUCCESS");
        assertThat(top.get().getActorAccountId()).isEqualTo("tom");
        assertThat(top.get().getDetails()).isEqualTo("{\"ip\":\"127.0.0.1\"}");

        var page = auditLogs.search(null, "AUTH_LOGIN_SUCCESS", PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isGreaterThanOrEqualTo(1);
    }
}
