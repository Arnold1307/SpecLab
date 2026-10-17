package de.acme.speclab.workflow.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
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
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Same context configuration as AuthApiTest so the Spring context is reused.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class WorkflowApprovalSpoofTest {
    static final String PASSWORD = "tom-demo-pw-1";
    static final String TEMPLATE_KEY = "spoof-test-flow";
    static final String TEMPLATE_JSON = """
            {
              "id": "spoof-test-flow", "name": "Spoof Test Flow", "version": "1.0",
              "description": "Approval spoofing test",
              "stages": [
                {"id": "draft", "name": "Draft", "description": "d", "approvers": [],
                 "requiredApprovals": 0, "syncJiraStatus": "To Do"},
                {"id": "review", "name": "Review", "description": "r",
                 "approvers": ["role:lead-engineer", "role:product-owner"],
                 "requiredApprovals": 2, "timeout": 3600, "timeoutUnit": "seconds",
                 "syncJiraStatus": "In Review"}
              ]
            }
            """;

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @Autowired WorkflowTemplateRepository templateRepo;
    @Autowired WorkflowInstanceRepository instanceRepo;
    @Autowired ApprovalDecisionRepository approvalRepo;
    @Autowired WorkflowEventRepository eventRepo;
    @Autowired WorkItems workItems;
    @Autowired WorkflowService workflowService;
    @Autowired WorkflowQueryService queryService;
    @Autowired JdbcTemplate jdbc;

    private WorkItemView workItem;

    @BeforeEach
    void setUp() {
        if (users.findByUsername("tom").isEmpty()) {
            accounts.create("tom", PASSWORD, "tom", false);
        }
        if (templateRepo.findByTemplateKey(TEMPLATE_KEY).isEmpty()) {
            templateRepo.save(new WorkflowTemplate(null, TEMPLATE_KEY, "Spoof Test Flow", "1.0",
                    TEMPLATE_JSON, Instant.now(), Instant.now()));
        }
        workItem = workItems.get("PROJ-362");
        jdbc.update("""
                INSERT INTO demo_jira_ticket (key, title, type, priority, status, description, linked, module_hint)
                VALUES ('PROJ-362', 'PDF-Export', 'Story', 'MEDIUM', 'To Do', 'Desc', false, 'Rechnung')
                ON CONFLICT (key) DO UPDATE SET status = 'To Do'
                """);
        cleanup();
        queryService.startWorkflow(workItem.id(), TEMPLATE_KEY);
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        workflowService.transitionStage(instance.getId(), "review", TriggeredBy.USER, false);
    }

    @AfterEach
    void cleanup() {
        instanceRepo.findByWorkItemId(workItem.id()).ifPresent(inst -> {
            approvalRepo.deleteAll(approvalRepo.findByWorkflowInstanceId(inst.getId()));
            eventRepo.deleteAll(eventRepo.findByWorkflowInstanceIdOrderByCreatedAtDesc(inst.getId()));
            instanceRepo.delete(inst);
        });
    }

    @Test void approvalIsRecordedForLoggedInPersonaRegardlessOfBody() throws Exception {
        Cookie session = loginAsTom();
        Cookie xsrf = xsrf();
        mvc.perform(post("/api/features/" + workItem.key() + "/workflow/approve")
                .cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVED\",\"personaId\":\"paul\"}"))
           .andExpect(status().isOk());

        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        List<ApprovalDecision> decisions = approvalRepo.findByWorkflowInstanceId(instance.getId());
        assertThat(decisions).extracting(ApprovalDecision::getPersonaId).containsExactly("tom");
    }

    @Test void pendingApprovalsIgnoreQueryPersonaId() throws Exception {
        Cookie session = loginAsTom();
        String plain = mvc.perform(get("/api/workflows/approvals/pending").cookie(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String spoofed = mvc.perform(get("/api/workflows/approvals/pending?personaId=sara").cookie(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(plain).contains(workItem.key());
        assertThat(spoofed).isEqualTo(plain);
    }

    @Test void boardIgnoresQueryPersonaId() throws Exception {
        Cookie session = loginAsTom();
        String plain = mvc.perform(get("/api/workflows/board").cookie(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String spoofed = mvc.perform(get("/api/workflows/board?personaId=sara").cookie(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(plain).contains(workItem.key());
        assertThat(spoofed).isEqualTo(plain);
    }

    private Cookie xsrf() throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).as("XSRF-TOKEN cookie from /api/auth/status").isNotNull();
        return xsrf;
    }

    private Cookie loginAsTom() throws Exception {
        Cookie xsrf = xsrf();
        Cookie session = mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"tom\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk())
           .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).as("SESSION cookie after login").isNotNull();
        return session;
    }
}
