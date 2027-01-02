package de.acme.speclab.identity.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.identity.infrastructure.ApiTokenRepository;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.workflow.application.WorkflowQueryService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Set;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ApiTokenIntegrationTest {

    static final java.util.UUID DEFAULT_PROJECT = java.util.UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final String PASSWORD = "tom-test-pw-1";
    static final String TEMPLATE_KEY = "token-test-flow";
    static final String TEMPLATE_JSON = """
            {
              "id": "token-test-flow", "name": "Token Test Flow", "version": "1.0",
              "description": "API token test",
              "stages": [
                {"id": "draft", "name": "Draft", "description": "d", "approvers": [],
                 "requiredApprovals": 0, "syncJiraStatus": "To Do"},
                {"id": "review", "name": "Review", "description": "r",
                 "approvers": ["role:lead-engineer"], "requiredApprovals": 1, "syncJiraStatus": "In Review"}
              ]
            }
            """;

    @Autowired MockMvc mvc;
    @Autowired ApiTokenService tokenService;
    @Autowired ApiTokenRepository tokenRepo;
    @Autowired AccountService accountService;
    @Autowired AppUserRepository userRepo;
    @Autowired WorkflowQueryService queryService;
    @Autowired WorkflowService workflowService;
    @Autowired WorkflowTemplateRepository templateRepo;
    @Autowired WorkflowInstanceRepository instanceRepo;
    @Autowired ApprovalDecisionRepository approvalRepo;
    @Autowired WorkflowEventRepository eventRepo;
    @Autowired WorkItems workItems;
    @Autowired JdbcTemplate jdbc;

    private WorkItemView workItem;

    @BeforeEach
    void setUp() {
        if (userRepo.findByUsername("tom").isEmpty()) {
            accountService.create("tom", PASSWORD, "tom", false);
        }
        if (templateRepo.findByTemplateKey(TEMPLATE_KEY).isEmpty()) {
            templateRepo.save(new WorkflowTemplate(null, TEMPLATE_KEY, "Token Test Flow", "1.0",
                    TEMPLATE_JSON, Instant.now(), Instant.now()));
        }
        workItem = workItems.get("PROJ-362");
        cleanup();
        queryService.startWorkflow(workItem.id(), TEMPLATE_KEY);
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        workflowService.transitionStage(instance.getId(), "review", TriggeredBy.USER, false);
    }

    @AfterEach
    void cleanup() {
        if (workItem != null) {
            instanceRepo.findByWorkItemId(workItem.id()).ifPresent(inst -> {
                approvalRepo.deleteAll(approvalRepo.findByWorkflowInstanceId(inst.getId()));
                eventRepo.deleteAll(eventRepo.findByWorkflowInstanceIdOrderByCreatedAtDesc(inst.getId()));
                instanceRepo.delete(inst);
            });
        }
    }

    @Test
    void apiTokenCanReadWorkflowStatus() throws Exception {
        var created = tokenService.createToken(
                "Read Token",
                "tom",
                DEFAULT_PROJECT,
                Set.of("workflow:read"),
                Instant.now().plusSeconds(3600)
        );

        mvc.perform(get("/api/features/" + workItem.key() + "/workflow")
                .header("Authorization", "Bearer " + created.rawToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage").value("review"));
    }

    @Test
    void apiTokenIsForbiddenFromApprovingWorkflowGate() throws Exception {
        var created = tokenService.createToken(
                "Trigger Token",
                "tom",
                DEFAULT_PROJECT,
                Set.of("workflow:trigger", "workflow:read"),
                Instant.now().plusSeconds(3600)
        );

        // Approval with Bearer token must fail-closed with 403 Forbidden
        mvc.perform(post("/api/features/" + workItem.key() + "/workflow/approve")
                .header("Authorization", "Bearer " + created.rawToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVED\",\"comment\":\"Approved via token\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void apiTokenCannotOverrideAGateEvenForAProjectAdmin() throws Exception {
        String roles = jdbc.queryForObject(
                "SELECT roles FROM project_membership WHERE project_id = ? AND persona_id = 'tom'", String.class, DEFAULT_PROJECT);
        jdbc.update("UPDATE project_membership SET roles = 'PROJECT_ADMIN,DEV' WHERE project_id = ? AND persona_id = 'tom'",
                DEFAULT_PROJECT);
        try {
            String raw = tokenService.createToken("Force", "tom", DEFAULT_PROJECT, Set.of("workflow:trigger"), null).rawToken();
            mvc.perform(post("/api/features/" + workItem.key() + "/workflow/transition")
                    .header("Authorization", "Bearer " + raw)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"targetStage\":\"draft\",\"force\":true}"))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("UPDATE project_membership SET roles = ? WHERE project_id = ? AND persona_id = 'tom'", roles, DEFAULT_PROJECT);
        }
    }

    @Test
    void workflowNeedsAProjectAndTheScope() throws Exception {
        String unbound = tokenService.createToken("Ohne Projekt", "tom", null, Set.of("workflow:read"), null).rawToken();
        mvc.perform(get("/api/features/" + workItem.key() + "/workflow").header("Authorization", "Bearer " + unbound))
                .andExpect(status().isNotFound());
        String read = tokenService.createToken("Nur lesen", "tom", DEFAULT_PROJECT, Set.of("workflow:read"), null).rawToken();
        mvc.perform(post("/api/features/" + workItem.key() + "/workflow/resubmit").header("Authorization", "Bearer " + read))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenManagementEndpointsViaSession() throws Exception {
        Cookie session = loginAsTom();
        Cookie xsrf = xsrf();

        // 1. Create token
        String response = mvc.perform(post("/api/tokens")
                .cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "name": "Integration Test Token",
                          "projectId": "00000000-0000-0000-0000-000000000001",
                          "scopes": ["workflow:read", "spec:export"]
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.prefix").value(org.hamcrest.Matchers.startsWith("slk_")))
                .andReturn().getResponse().getContentAsString();

        // 2. List tokens
        mvc.perform(get("/api/tokens")
                .cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    private Cookie loginAsTom() throws Exception {
        Cookie xsrf = xsrf();
        var res = mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"tom\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        Cookie session = res.getCookie("SESSION");
        assertThat(session).as("login must set a SESSION cookie").isNotNull();
        return session;
    }

    private Cookie xsrf() throws Exception {
        return mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }
}
