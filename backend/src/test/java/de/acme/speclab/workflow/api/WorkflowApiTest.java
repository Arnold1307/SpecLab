package de.acme.speclab.workflow.api;

import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class WorkflowApiTest {

    private static final String STANDARD_TEMPLATE_JSON = """
            {
              "id": "standard-approval",
              "name": "Standard Approval Flow",
              "version": "1.0",
              "description": "Standard 5-stage software delivery workflow",
              "stages": [
                {
                  "id": "draft",
                  "name": "Entwurf",
                  "description": "Drafting",
                  "approvers": [],
                  "requiredApprovals": 0
                },
                {
                  "id": "proposal",
                  "name": "Proposal",
                  "description": "Review",
                  "approvers": ["role:lead-engineer", "role:product-owner"],
                  "requiredApprovals": 2,
                  "timeout": 86400,
                  "timeoutUnit": "seconds"
                },
                {
                  "id": "approved",
                  "name": "Freigabe",
                  "description": "Accepted",
                  "approvers": [],
                  "requiredApprovals": 0
                },
                {
                  "id": "deploy",
                  "name": "Bereitstellung",
                  "description": "Deployment",
                  "approvers": [],
                  "requiredApprovals": 0
                },
                {
                  "id": "done",
                  "name": "Fertig",
                  "description": "Done",
                  "approvers": [],
                  "requiredApprovals": 0
                }
              ]
            }
            """;

    @Autowired MockMvc mvc;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkflowInstanceRepository instances;
    @Autowired ApprovalDecisionRepository decisions;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkItems workItems;

    private WorkflowTemplate template;
    private WorkItemView workItem;
    private WorkflowInstance instance;

    @BeforeEach
    void setup() {
        template = templates.findByTemplateKey("standard-approval")
                .map(existing -> templates.save(new WorkflowTemplate(
                        existing.getId(), "standard-approval", "Standard Approval Flow", "1.0",
                        STANDARD_TEMPLATE_JSON, existing.getCreatedAt(), Instant.now())))
                .orElseGet(() -> templates.save(new WorkflowTemplate(
                        null, "standard-approval", "Standard Approval Flow", "1.0",
                        STANDARD_TEMPLATE_JSON, Instant.now(), Instant.now())));

        workItem = workItems.get("PROJ-365");

        instance = instances.findByWorkItemId(workItem.id())
                .map(existing -> {
                    decisions.deleteAll(decisions.findByWorkflowInstanceId(existing.getId()));
                    events.deleteAll(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(existing.getId()));
                    return instances.save(new WorkflowInstance(
                            existing.getId(), workItem.id(), template.getId(), "proposal",
                            Instant.now(), existing.getCreatedAt(), Instant.now()));
                })
                .orElseGet(() -> instances.save(new WorkflowInstance(
                        null, workItem.id(), template.getId(), "proposal",
                        Instant.now(), Instant.now(), Instant.now())));

        instances.findByWorkItemId(workItems.get("PROJ-362").id()).ifPresent(inst -> {
            decisions.deleteAll(decisions.findByWorkflowInstanceId(inst.getId()));
            events.deleteAll(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(inst.getId()));
            instances.delete(inst);
        });
    }

    // --- Templates Endpoints ---

    @Test
    void listTemplatesReturnsSavedTemplates() throws Exception {
        mvc.perform(get("/api/workflows/templates").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", not(empty())))
                .andExpect(jsonPath("$[?(@.templateKey=='standard-approval')].name").value("Standard Approval Flow"));
    }

    @Test
    void getTemplateByIdAndKey() throws Exception {
        mvc.perform(get("/api/workflows/templates/" + template.getId()).with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templateKey").value("standard-approval"))
                .andExpect(jsonPath("$.name").value("Standard Approval Flow"));

        mvc.perform(get("/api/workflows/templates/standard-approval").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templateKey").value("standard-approval"));
    }

    @Test
    void getTemplateNotFoundReturns404() throws Exception {
        mvc.perform(get("/api/workflows/templates/non-existent-template").with(AsPersona.as("lena")))
                .andExpect(status().isNotFound());
    }

    @Test
    void createTemplateSuccess() throws Exception {
        String body = """
                {
                  "templateKey": "custom-track",
                  "name": "Custom Track",
                  "version": "1.0",
                  "definition": "{\\"id\\":\\"custom-track\\",\\"name\\":\\"Custom Track\\",\\"version\\":\\"1.0\\",\\"stages\\":[{\\"id\\":\\"draft\\",\\"name\\":\\"Draft\\",\\"approvers\\":[],\\"requiredApprovals\\":0}]}"
                }
                """;

        mvc.perform(post("/api/workflows/templates").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.templateKey").value("custom-track"))
                .andExpect(jsonPath("$.name").value("Custom Track"));
    }

    @Test
    void createTemplateRejectsDuplicateKey() throws Exception {
        String body = """
                {
                  "templateKey": "standard-approval",
                  "name": "Duplicate",
                  "version": "1.0",
                  "definition": "{\\"id\\":\\"standard-approval\\",\\"name\\":\\"Duplicate\\",\\"version\\":\\"1.0\\",\\"stages\\":[{\\"id\\":\\"draft\\",\\"name\\":\\"Draft\\",\\"approvers\\":[],\\"requiredApprovals\\":0}]}"
                }
                """;

        mvc.perform(post("/api/workflows/templates").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void createTemplateRejectsInvalidSchema() throws Exception {
        String body = """
                {
                  "templateKey": "invalid-schema",
                  "name": "Invalid",
                  "version": "1.0",
                  "definition": "{\\"id\\":\\"invalid\\",\\"name\\":\\"Invalid\\",\\"version\\":\\"1.0\\",\\"stages\\":[]}"
                }
                """;

        mvc.perform(post("/api/workflows/templates").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void cloneTemplateSuccess() throws Exception {
        String body = """
                {
                  "newTemplateKey": "standard-approval-copy",
                  "newName": "Customized Standard Approval",
                  "newVersion": "1.1"
                }
                """;

        mvc.perform(post("/api/workflows/templates/standard-approval/clone").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.templateKey").value("standard-approval-copy"))
                .andExpect(jsonPath("$.name").value("Customized Standard Approval"))
                .andExpect(jsonPath("$.version").value("1.1"));
    }

    @Test
    void cloneTemplateNotFoundReturns404() throws Exception {
        String body = """
                {
                  "newTemplateKey": "copy-of-missing"
                }
                """;

        mvc.perform(post("/api/workflows/templates/missing-template/clone").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
    }

    // --- Status and Resolution Endpoints ---

    @Test
    void getWorkflowStatusByFeatureKeyAndAlias() throws Exception {
        mvc.perform(get("/api/features/PROJ-365/workflow").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workItemId").value(workItem.id().toString()))
                .andExpect(jsonPath("$.currentStage").value("proposal"))
                .andExpect(jsonPath("$.paused").value(false))
                .andExpect(jsonPath("$.stages", hasSize(5)))
                .andExpect(jsonPath("$.stages[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.stages[1].status").value("CURRENT"))
                .andExpect(jsonPath("$.stages[2].status").value("UPCOMING"))
                .andExpect(jsonPath("$.currentGate.stage").value("proposal"))
                .andExpect(jsonPath("$.currentGate.requiredApprovals").value(2))
                .andExpect(jsonPath("$.currentGate.approvedCount").value(0))
                .andExpect(jsonPath("$.currentGate.met").value(false));

        // Alias path /api/work-items/{id}/workflow
        mvc.perform(get("/api/work-items/PROJ-365/workflow").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage").value("proposal"));

        // By instance UUID
        mvc.perform(get("/api/features/" + instance.getId() + "/workflow").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instanceId").value(instance.getId().toString()));
    }

    @Test
    void getWorkflowStatusNotFoundReturns404() throws Exception {
        mvc.perform(get("/api/features/NON-EXISTENT-KEY/workflow").with(AsPersona.as("lena")))
                .andExpect(status().isNotFound());
    }

    @Test
    void startWorkflowCreatesInstanceForUnassignedWorkItem() throws Exception {
        // PROJ-362 has no workflow instance
        String body = """
                {
                  "templateKey": "standard-approval"
                }
                """;

        mvc.perform(post("/api/features/PROJ-362/workflow").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStage").value("draft"))
                .andExpect(jsonPath("$.paused").value(false));

        // Duplicate start fails
        mvc.perform(post("/api/features/PROJ-362/workflow").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    // --- Approvals Endpoints ---

    @Test
    void approveRecordsDecisionAndUpdatesGate() throws Exception {
        String body = """
                {
                  "decision": "APPROVED",
                  "comment": "LGTM from engineering lead"
                }
                """;

        // tom has Role DEV -> maps to role:lead-engineer
        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGate.approvedCount").value(1))
                .andExpect(jsonPath("$.currentGate.met").value(false))
                .andExpect(jsonPath("$.decisions", hasSize(1)))
                .andExpect(jsonPath("$.decisions[0].personaId").value("tom"))
                .andExpect(jsonPath("$.decisions[0].decision").value("APPROVED"))
                .andExpect(jsonPath("$.decisions[0].comment").value("LGTM from engineering lead"));

        // paul has Role PO -> maps to role:product-owner
        String paulBody = """
                {
                  "decision": "APPROVED",
                  "comment": "PO approval"
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("paul"))
                        .contentType(MediaType.APPLICATION_JSON).content(paulBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGate.approvedCount").value(2))
                .andExpect(jsonPath("$.currentGate.met").value(true));
    }

    @Test
    void approveWithUnassignedApproverFails() throws Exception {
        // lena has Role RE -> unmapped / not an assigned approver for proposal stage
        String body = """
                {
                  "decision": "APPROVED",
                  "comment": "RE wants to approve"
                }
                """;

        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void approveDuplicateDecisionFails() throws Exception {
        String body = """
                {
                  "decision": "APPROVED",
                  "comment": "First"
                }
                """;

        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectPausesWorkflowAndBlocksTransitionsUntilResubmit() throws Exception {
        String rejectBody = """
                {
                  "decision": "REJECTED",
                  "comment": "Needs rework"
                }
                """;

        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(rejectBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(true));

        // Normal transition is blocked when paused
        String moveBody = """
                {
                  "targetStage": "approved",
                  "force": false
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(moveBody))
                .andExpect(status().isConflict());

        // Re-submit unpauses workflow
        mvc.perform(post("/api/features/PROJ-365/workflow/resubmit").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(false))
                .andExpect(jsonPath("$.currentStage").value("proposal"));

        // Calling resubmit when not paused returns 409
        mvc.perform(post("/api/features/PROJ-365/workflow/resubmit").with(AsPersona.as("lena")))
                .andExpect(status().isConflict());
    }

    // --- Transitions Endpoints ---

    @Test
    void transitionRefusedWhenGateUnmetWithoutForce() throws Exception {
        String body = """
                {
                  "targetStage": "approved",
                  "force": false
                }
                """;

        mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void transitionWithForceOverridesGate() throws Exception {
        String body = """
                {
                  "targetStage": "approved",
                  "force": true
                }
                """;

        mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage").value("approved"));
    }

    @Test
    void onlyAdminsMayOverrideAGate() throws Exception {
        for (String persona : new String[] {"tom", "paul", "sara"}) {
            mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as(persona))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetStage\":\"approved\",\"force\":true}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/features/PROJ-365/workflow").with(AsPersona.as("tom")))
                .andExpect(jsonPath("$.currentStage").value("proposal"));
    }

    // --- History Endpoint ---

    @Test
    void historyReturnsAuditEvents() throws Exception {
        // Trigger forced transition to write a GateOverridden event
        String body = """
                {
                  "targetStage": "approved",
                  "force": true
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        // Normal transition from approved to deploy writes a StageChanged event
        String nextBody = """
                {
                  "targetStage": "deploy",
                  "force": false
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/transition").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(nextBody))
                .andExpect(status().isOk());

        mvc.perform(get("/api/features/PROJ-365/workflow/history").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", not(empty())))
                .andExpect(jsonPath("$[?(@.eventType=='GateOverridden')]").exists())
                .andExpect(jsonPath("$[?(@.eventType=='StageChanged')]").exists());
    }

    // --- Pending Approvals Endpoint ---

    @Test
    void pendingApprovalsFiltersForPersonaRole() throws Exception {
        // PROJ-365 is in proposal stage requiring role:lead-engineer and role:product-owner
        // tom has Role DEV -> maps to role:lead-engineer
        mvc.perform(get("/api/workflows/approvals/pending").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.workItemKey=='PROJ-365')]").exists());

        // paul has Role PO -> maps to role:product-owner
        mvc.perform(get("/api/workflows/approvals/pending").with(AsPersona.as("paul")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.workItemKey=='PROJ-365')]").exists());

        // After tom approves, it should no longer be pending for tom
        String body = """
                {
                  "decision": "APPROVED",
                  "comment": "Done"
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mvc.perform(get("/api/workflows/approvals/pending").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.workItemKey=='PROJ-365')]").isEmpty());

        // But still pending for paul
        mvc.perform(get("/api/workflows/approvals/pending").with(AsPersona.as("paul")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.workItemKey=='PROJ-365')]").exists());
    }

    // --- Workflow Board Endpoint ---

    @Test
    void boardReturnsColumnsAndCounts() throws Exception {
        mvc.perform(get("/api/workflows/board").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns", hasSize(greaterThanOrEqualTo(5))))
                .andExpect(jsonPath("$.counts.total", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.counts.awaitingMe", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.counts.blocked", equalTo(0)));

        // Filter AWAITING_ME
        mvc.perform(get("/api/workflows/board?filter=AWAITING_ME").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[?(@.stage=='proposal')].cards[0].key").value("PROJ-365"));

        // Reject to pause
        String rejectBody = """
                {
                  "decision": "REJECTED",
                  "comment": "Block board card"
                }
                """;
        mvc.perform(post("/api/features/PROJ-365/workflow/approve").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content(rejectBody))
                .andExpect(status().isOk());

        // Filter BLOCKED
        mvc.perform(get("/api/workflows/board?filter=BLOCKED").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.blocked", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.columns[?(@.stage=='proposal')].cards[0].key").value("PROJ-365"));
    }
}
