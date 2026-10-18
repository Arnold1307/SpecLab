package de.acme.speclab.retention;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.audit.application.AuditLogService;
import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.retention.application.RetentionProperties;
import de.acme.speclab.retention.application.RetentionService;
import de.acme.speclab.shared.Role;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class RetentionServiceTest {
    @Autowired RetentionService retention;
    @Autowired AuditLogService audit;
    @Autowired JdbcTemplate jdbc;
    @Autowired Personas personas;
    @Autowired AppUserRepository users;
    @Autowired RetentionProperties properties;
    @org.junit.jupiter.api.BeforeEach
    void isolateAuditChain() { jdbc.update("delete from audit_log"); }

    @Test
    void prunesOnlyExpiredContentPreservesMetadataAndChainAndIsIdempotent() {
        UUID old = insertCall(100);
        UUID recent = insertCall(1);
        var before = jdbc.queryForMap("select provider, model, tokens_in, tokens_out, latency_ms, status, created_at from llm_call where id = ?", old);
        int count = retention.pruneOldLlmPrompts(90);
        assertThat(count).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForMap("select provider, model, tokens_in, tokens_out, latency_ms, status, created_at from llm_call where id = ?", old)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select prompt_text from llm_call where id = ?", String.class, old)).isEqualTo("[PURGED BY RETENTION POLICY]");
        assertThat(jdbc.queryForObject("select response_text from llm_call where id = ?", String.class, old)).isEqualTo("[PURGED BY RETENTION POLICY]");
        assertThat(jdbc.queryForObject("select prompt_text from llm_call where id = ?", String.class, recent)).isEqualTo("private prompt");
        assertThat(retention.pruneOldLlmPrompts(90)).isZero();
        assertThat(audit.verifyChain().valid()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'RETENTION_PRUNED_LLM_CALLS'", Integer.class)).isGreaterThanOrEqualTo(2);
        assertThatIllegalArgumentException().isThrownBy(() -> retention.pruneOldLlmPrompts(0));
    }

    @Test
    void pseudonymizesOnlyLongDisabledAccountsAndPreservesAuditChain() {
        String departed = createAccount(false, 100);
        String recent = createAccount(false, 1);
        String active = createAccount(true, 100);
        retention.pseudonymizeDepartedPersonas();
        String pseudonym = personas.find(departed).orElseThrow().name();
        assertThat(pseudonym).startsWith("Ehemalige Person #");
        assertThat(personas.find(recent).orElseThrow().name()).isEqualTo("Private Name");
        assertThat(personas.find(active).orElseThrow().name()).isEqualTo("Private Name");
        assertThat(retention.pseudonymizeDepartedPersonas()).isZero();
        assertThat(personas.find(departed).orElseThrow().name()).isEqualTo(pseudonym);
        assertThat(audit.verifyChain().valid()).isTrue();
    }

    @Test
    void disabledPseudonymizationDoesNothing() {
        String id = createAccount(false, 100);
        properties.setPseudonymizationEnabled(false);
        try {
            assertThat(retention.pseudonymizeDepartedPersonas()).isZero();
            assertThat(personas.find(id).orElseThrow().name()).isEqualTo("Private Name");
        } finally { properties.setPseudonymizationEnabled(true); }
    }

    private UUID insertCall(int days) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into llm_call(id, purpose, provider, model, tokens_in, tokens_out, latency_ms, status, created_at, prompt_text, response_text) values (?, 'QUESTION', 'test', 'test-model', 5, 7, 42, 'OK', ?, 'private prompt', 'private response')",
                id, java.sql.Timestamp.from(Instant.now().minus(days, ChronoUnit.DAYS)));
        return id;
    }

    private String createAccount(boolean enabled, int days) {
        String id = UUID.randomUUID().toString().replace("-", "");
        personas.provisionIfAbsent(id, "Private Name", Role.DEV, "blue");
        var user = new AppUser(id, "unused-hash", id, false);
        user.setEnabled(enabled);
        users.saveAndFlush(user);
        if (!enabled) jdbc.update("update app_users set disabled_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(days, ChronoUnit.DAYS)), user.getId());
        return id;
    }
}
