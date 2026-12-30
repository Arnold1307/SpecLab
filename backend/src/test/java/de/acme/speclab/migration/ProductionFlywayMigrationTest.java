package de.acme.speclab.migration;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

// Production layout: only db/migration (schema DDL, no seed data). Bootstrap admin is supplied via env-style properties.
@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("prod")
@TestPropertySource(properties = {
    "spring.flyway.locations=classpath:db/migration",
    "speclab.ai.api-key-present=test-key",
    "SPECLAB_BOOTSTRAP_ADMIN_USERNAME=ops-admin",
    "SPECLAB_BOOTSTRAP_ADMIN_PASSWORD=bootstrap-pw-1",
    "SPECLAB_BOOTSTRAP_ADMIN_PERSONA=ops-admin-persona"
})
class ProductionFlywayMigrationTest {
    @Autowired JdbcClient jdbc;
    @Autowired AppUserRepository users;

    @Test
    void migratesToLatestSchemaWithoutSeedData() {
        assertThat(jdbc.sql("select count(*) from flyway_schema_history where version = '13' and success")
            .query(Long.class).single()).isEqualTo(1L);
        assertThat(count("work_item")).isZero();
        assertThat(count("local_ticket")).isZero();
        assertThat(count("workflow_instances")).isZero();
    }

    @Test
    void bootstrapAdminAndPersonaAreProvisioned() {
        assertThat(users.findByUsername("ops-admin")).isPresent();
        assertThat(jdbc.sql("select count(*) from persona where id = 'ops-admin-persona'")
            .query(Long.class).single()).isEqualTo(1L);
    }

    private long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }
}
