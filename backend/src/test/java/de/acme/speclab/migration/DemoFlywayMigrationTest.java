package de.acme.speclab.migration;

import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

// Demo layout: db/migration plus db/demo, so the seeded personas, work items and workflow templates are present.
@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
class DemoFlywayMigrationTest {
    @Autowired JdbcClient jdbc;

    @Test
    void seedsDemoWorkItems() {
        assertThat(jdbc.sql("select count(*) from work_item").query(Long.class).single()).isEqualTo(22L);
    }

    @Test
    void seedsDemoPersonas() {
        assertThat(jdbc.sql("select id from persona").query(String.class).list())
            .contains("lena", "tom", "sara", "paul");
    }

    @Test
    void seedsWorkflowTemplates() {
        assertThat(jdbc.sql("select template_key from workflow_templates").query(String.class).list())
            .contains("standard-approval", "fast-track", "security-review");
    }
}
