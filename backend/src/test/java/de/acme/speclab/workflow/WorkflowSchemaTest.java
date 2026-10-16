package de.acme.speclab.workflow;

import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class WorkflowSchemaTest {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void shouldHaveWorkflowTablesWithCorrectSchema() {
        // Verify workflow_templates table exists
        assertThat(tableExists("workflow_templates")).isTrue();
        assertThat(columnExists("workflow_templates", "id")).isTrue();
        assertThat(columnExists("workflow_templates", "template_key")).isTrue();
        assertThat(columnExists("workflow_templates", "name")).isTrue();
        assertThat(columnExists("workflow_templates", "version")).isTrue();
        assertThat(columnExists("workflow_templates", "definition")).isTrue();
        assertThat(columnExists("workflow_templates", "created_at")).isTrue();
        assertThat(columnExists("workflow_templates", "updated_at")).isTrue();

        // Verify workflow_instances table exists
        assertThat(tableExists("workflow_instances")).isTrue();
        assertThat(columnExists("workflow_instances", "id")).isTrue();
        assertThat(columnExists("workflow_instances", "work_item_id")).isTrue();
        assertThat(columnExists("workflow_instances", "template_id")).isTrue();
        assertThat(columnExists("workflow_instances", "current_stage")).isTrue();
        assertThat(columnExists("workflow_instances", "stage_entered_at")).isTrue();
        assertThat(columnExists("workflow_instances", "created_at")).isTrue();
        assertThat(columnExists("workflow_instances", "updated_at")).isTrue();

        // Verify workflow_approvals table exists
        assertThat(tableExists("workflow_approvals")).isTrue();
        assertThat(columnExists("workflow_approvals", "id")).isTrue();
        assertThat(columnExists("workflow_approvals", "workflow_instance_id")).isTrue();
        assertThat(columnExists("workflow_approvals", "persona_id")).isTrue();
        assertThat(columnExists("workflow_approvals", "decision")).isTrue();
        assertThat(columnExists("workflow_approvals", "comment")).isTrue();
        assertThat(columnExists("workflow_approvals", "decided_at")).isTrue();
        assertThat(columnExists("workflow_approvals", "created_at")).isTrue();

        // Verify workflow_events table exists
        assertThat(tableExists("workflow_events")).isTrue();
        assertThat(columnExists("workflow_events", "id")).isTrue();
        assertThat(columnExists("workflow_events", "workflow_instance_id")).isTrue();
        assertThat(columnExists("workflow_events", "event_type")).isTrue();
        assertThat(columnExists("workflow_events", "from_stage")).isTrue();
        assertThat(columnExists("workflow_events", "to_stage")).isTrue();
        assertThat(columnExists("workflow_events", "triggered_by")).isTrue();
        assertThat(columnExists("workflow_events", "details")).isTrue();
        assertThat(columnExists("workflow_events", "created_at")).isTrue();
    }

    @Test
    void shouldHaveIndexesForWorkflowPerformance() {
        assertThat(indexExists("idx_workflow_instances_work_item_id")).isTrue();
        assertThat(indexExists("idx_workflow_instances_template_id")).isTrue();
        assertThat(indexExists("idx_workflow_instances_current_stage")).isTrue();
        assertThat(indexExists("idx_workflow_approvals_workflow_instance_id")).isTrue();
        assertThat(indexExists("idx_workflow_approvals_persona_id")).isTrue();
        assertThat(indexExists("idx_workflow_approvals_decided_at")).isTrue();
        assertThat(indexExists("idx_workflow_events_workflow_instance_id")).isTrue();
        assertThat(indexExists("idx_workflow_events_created_at")).isTrue();
    }

    @Test
    void shouldSeedDefaultTemplatesAndDemoInstances() {
        Integer templateCount = jdbc.sql("SELECT COUNT(*) FROM workflow_templates").query(Integer.class).single();
        assertThat(templateCount).isGreaterThanOrEqualTo(4);

        Integer instanceCount = jdbc.sql("SELECT COUNT(*) FROM workflow_instances").query(Integer.class).single();
        assertThat(instanceCount).isGreaterThanOrEqualTo(3);
    }

    private boolean tableExists(String tableName) {
        Integer count = jdbc.sql(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?")
            .param(tableName)
            .query(Integer.class)
            .single();
        return count != null && count > 0;
    }

    private boolean columnExists(String tableName, String columnName) {
        Integer count = jdbc.sql(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = ? AND column_name = ?")
            .param(tableName)
            .param(columnName)
            .query(Integer.class)
            .single();
        return count != null && count > 0;
    }

    private boolean indexExists(String indexName) {
        Integer count = jdbc.sql(
                "SELECT COUNT(*) FROM pg_indexes WHERE indexname = ?")
            .param(indexName)
            .query(Integer.class)
            .single();
        return count != null && count > 0;
    }
}
