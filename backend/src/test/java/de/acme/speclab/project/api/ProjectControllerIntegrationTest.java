package de.acme.speclab.project.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.project.domain.Project;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ProjectControllerIntegrationTest {

    static final String PASSWORD = "test-password-123";

    @Autowired MockMvc mvc;
    @Autowired ProjectService projectService;
    @Autowired AccountService accountService;
    @Autowired AppUserRepository userRepo;

    @BeforeEach
    void setUp() {
        if (userRepo.findByUsername("lena").isEmpty()) {
            accountService.create("lena", PASSWORD, "lena", false);
        }
        if (userRepo.findByUsername("tom").isEmpty()) {
            accountService.create("tom", PASSWORD, "tom", false);
        }
    }

    @Test
    void projectLifecycleAndRbac() throws Exception {
        Cookie lenaSession = login("lena");
        Cookie lenaXsrf = xsrf();

        // 1. Lena creates a new project "ALPHA"
        String createRes = mvc.perform(post("/api/projects")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "key": "ALPHA",
                          "name": "Project Alpha",
                          "description": "First project",
                          "defaultWorkflowTemplate": "standard-approval"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("ALPHA"))
                .andExpect(jsonPath("$.name").value("Project Alpha"))
                .andReturn().getResponse().getContentAsString();

        Project alpha = projectService.findByKey("ALPHA").orElseThrow();

        // 2. Lena can view project details and her roles include PROJECT_ADMIN
        mvc.perform(get("/api/projects/" + alpha.getId())
                .cookie(lenaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value("ALPHA"))
                .andExpect(jsonPath("$.myRoles").isArray());

        // 3. Tom currently has no access to ALPHA (throws NotFoundException -> 404 to avoid enumeration)
        Cookie tomSession = login("tom");
        mvc.perform(get("/api/projects/" + alpha.getId())
                .cookie(tomSession))
                .andExpect(status().isNotFound());

        // 4. Lena adds Tom as PO
        mvc.perform(post("/api/projects/" + alpha.getId() + "/members")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "personaId": "tom",
                          "roles": ["PO"]
                        }
                        """))
                .andExpect(status().isOk());

        // 5. Tom now has access to ALPHA
        mvc.perform(get("/api/projects/" + alpha.getId())
                .cookie(tomSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRoles[0]").value("PO"));

        // 6. Tom (as PO, not PROJECT_ADMIN) tries to add a group mapping -> 403 Forbidden
        Cookie tomXsrf = xsrf();
        mvc.perform(post("/api/projects/" + alpha.getId() + "/mappings")
                .cookie(tomSession, tomXsrf).header("X-XSRF-TOKEN", tomXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "idpGroup": "devops",
                          "roles": ["DEV"]
                        }
                        """))
                .andExpect(status().isForbidden());

        // 7. Lena (PROJECT_ADMIN) adds group mapping and reads it
        mvc.perform(post("/api/projects/" + alpha.getId() + "/mappings")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "idpGroup": "devops",
                          "roles": ["DEV"]
                        }
                        """))
                .andExpect(status().isOk());

        mvc.perform(get("/api/projects/" + alpha.getId() + "/mappings")
                .cookie(lenaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idpGroup").value("devops"));

        // 8. Lena deletes group mapping
        mvc.perform(delete("/api/projects/" + alpha.getId() + "/mappings/devops")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue()))
                .andExpect(status().isNoContent());

        // 9. Lena removes Tom from project
        mvc.perform(delete("/api/projects/" + alpha.getId() + "/members/tom")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue()))
                .andExpect(status().isNoContent());

        // 10. Tom's access is revoked (404 Not Found)
        mvc.perform(get("/api/projects/" + alpha.getId())
                .cookie(tomSession))
                .andExpect(status().isNotFound());
    }

    private Cookie login(String username) throws Exception {
        Cookie xsrf = xsrf();
        var res = mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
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
