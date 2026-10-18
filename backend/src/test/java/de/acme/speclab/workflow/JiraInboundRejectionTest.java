package de.acme.speclab.workflow;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

// Real transactions, real engine, no test transaction: this is how the poller calls the sync. The test fixture seed
// puts PROJ-365 in stage "proposal"; Jira "Done" points to "deploy", which skips "approved" and must be refused.
@SpringBootTest
@Import(TestcontainersConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JiraInboundRejectionTest {

    @Autowired WorkflowJiraSyncService jiraSync;
    @Autowired WorkItems workItems;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;

    @Test
    void refusedJumpIsRecordedAndDoesNotFailTheCaller() {
        var instance = instances.findByWorkItemId(workItems.get("PROJ-365").id()).orElseThrow();

        boolean moved = jiraSync.syncFromJira("PROJ-365", "Done");

        assertThat(moved).isFalse();
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()))
            .anyMatch(e -> "JIRA_DIVERGENCE".equals(e.getEventType()));
    }
}
