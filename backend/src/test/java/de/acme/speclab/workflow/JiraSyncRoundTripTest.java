package de.acme.speclab.workflow;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.workflow.application.ApprovalService;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.application.WorkflowQueryService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

// Full round trip across the real transaction boundaries: inbound Jira status -> review, approvals,
// internal move to done, outbound Jira status. Not @Transactional on purpose: the inbound sync runs in its
// own transaction, so every step has to be committed. The fixed ticket PROJ-362 is cleaned up before and after.
@SpringBootTest
@Import(TestcontainersConfig.class)
class JiraSyncRoundTripTest {

    private static final String TEMPLATE_JSON = """
            {
              "id": "e2e-roundtrip-flow",
              "name": "E2E Roundtrip Flow",
              "version": "1.0",
              "description": "Round trip test",
              "stages": [
                {"id": "draft", "name": "Draft", "description": "Initial draft",
                 "approvers": [], "requiredApprovals": 0, "syncJiraStatus": "To Do"},
                {"id": "review", "name": "Peer Review", "description": "Engineering and PO review",
                 "approvers": ["role:lead-engineer", "role:product-owner"], "requiredApprovals": 2,
                 "timeout": 3600, "timeoutUnit": "seconds", "syncJiraStatus": "In Review"},
                {"id": "done", "name": "Completed", "description": "Finished",
                 "approvers": [], "requiredApprovals": 0, "syncJiraStatus": "Done"}
              ]
            }
            """;

    private static final String TICKET = "PROJ-362";
    private static final String TEMPLATE_KEY = "e2e-roundtrip-flow";

    @Autowired WorkflowTemplateRepository templateRepo;
    @Autowired WorkflowInstanceRepository instanceRepo;
    @Autowired ApprovalDecisionRepository approvalRepo;
    @Autowired WorkflowEventRepository eventRepo;
    @Autowired WorkItems workItems;
    @Autowired WorkflowService workflowService;
    @Autowired ApprovalService approvalService;
    @Autowired WorkflowQueryService queryService;
    @Autowired WorkflowJiraSyncService jiraSyncService;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanStart() {
        removeInstance();
        jdbcTemplate.update("""
                INSERT INTO demo_jira_ticket (key, title, type, priority, status, description, linked, module_hint)
                VALUES (?, 'PDF-Export für Rechnungen', 'Story', 'MEDIUM', 'To Do', 'Desc', false, 'Rechnung')
                ON CONFLICT (key) DO UPDATE SET status = 'To Do'
                """, TICKET);
    }

    @AfterEach
    void cleanUp() {
        removeInstance();
    }

    @Test
    void inboundReviewApprovalsInternalDoneAndOutboundDoneRoundTrip() {
        WorkItemView workItem = workItems.get(TICKET);
        WorkflowTemplate template = templateRepo.findByTemplateKey(TEMPLATE_KEY)
            .map(existing -> templateRepo.save(new WorkflowTemplate(existing.getId(), TEMPLATE_KEY, "E2E Roundtrip Flow",
                "1.0", TEMPLATE_JSON, existing.getCreatedAt(), Instant.now())))
            .orElseGet(() -> templateRepo.save(new WorkflowTemplate(null, TEMPLATE_KEY, "E2E Roundtrip Flow", "1.0",
                TEMPLATE_JSON, Instant.now(), Instant.now())));
        queryService.startWorkflow(workItem.id(), template.getTemplateKey());
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());

        // 1. Jira moved to "In Review": the workflow advances draft -> review
        assertThat(jiraSyncService.syncFromJira(workItem.key(), "In Review")).isTrue();
        assertThat(instanceRepo.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("review");

        // 2. Both required approvals
        approvalService.recordApproval(instance.getId(), "tom", ApprovalDecision.Decision.APPROVED, "Approved by dev");
        approvalService.recordApproval(instance.getId(), "paul", ApprovalDecision.Decision.APPROVED, "Approved by PO");

        // 3. Internal move to done syncs the external status back to Jira
        workflowService.transitionStage(instance.getId(), "done", TriggeredBy.USER, false);
        jiraSyncService.syncToJira(instanceRepo.findById(instance.getId()).orElseThrow(), "done");

        String jiraStatus = jdbcTemplate.queryForObject(
            "SELECT status FROM demo_jira_ticket WHERE key = ?", String.class, workItem.key());
        assertThat(jiraStatus).isEqualTo("Done");
    }

    private void removeInstance() {
        WorkItemView item = workItems.get(TICKET);
        instanceRepo.findByWorkItemId(item.id()).ifPresent(inst -> {
            approvalRepo.deleteAll(approvalRepo.findByWorkflowInstanceId(inst.getId()));
            eventRepo.deleteAll(eventRepo.findByWorkflowInstanceIdOrderByCreatedAtDesc(inst.getId()));
            instanceRepo.delete(inst);
        });
    }
}
