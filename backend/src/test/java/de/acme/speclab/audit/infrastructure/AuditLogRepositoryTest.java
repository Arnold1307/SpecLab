package de.acme.speclab.audit.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.audit.ActorKind;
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
    AuditLogRepository auditLogRepo;

    @Test
    void persistAndQueryAuditLogEntry() {
        AuditLogEntry entry = new AuditLogEntry(
                UUID.randomUUID(),
                Instant.now(),
                "admin",
                ActorKind.USER,
                null,
                "USER_LOGIN",
                "USER",
                "admin",
                "{\"ip\": \"127.0.0.1\"}",
                "0000000000000000000000000000000000000000000000000000000000000000",
                "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2"
        );

        AuditLogEntry saved = auditLogRepo.saveAndFlush(entry);
        assertThat(saved.getSeq()).isNotNull();

        Optional<AuditLogEntry> top = auditLogRepo.findTopByOrderBySeqDesc();
        assertThat(top).isPresent();
        assertThat(top.get().getAction()).isEqualTo("USER_LOGIN");
        assertThat(top.get().getActorKind()).isEqualTo(ActorKind.USER);

        var paged = auditLogRepo.search(null, "USER_LOGIN", PageRequest.of(0, 10));
        assertThat(paged.getTotalElements()).isEqualTo(1);
    }
}
