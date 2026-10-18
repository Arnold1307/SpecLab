package de.acme.speclab.project.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.shared.Role;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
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
    @Autowired Personas personas;

    @BeforeEach
    void setUp() {
        personas.provisionIfAbsent("pc-lena", "PC Lena", Role.DEV, "#3b82f6");
        personas.provisionIfAbsent("pc-tom", "PC Tom", Role.DEV, "#10b981");
        if (userRepo.findByUsername("pc-lena").isEmpty()) {
            accountService.create("pc-lena", PASSWORD, "pc-lena", false);
        }
        if (userRepo.findByUsername("pc-tom").isEmpty()) {
            accountService.create("pc-tom", PASSWORD, "pc-tom", false);
        }
    }

    @Test
    void addingMemberWithUnknownPersonaIdIsRejectedNotServerError() throws Exception {
        Cookie lenaSession = login("pc-lena");
        Cookie lenaXsrf = xsrf();
        createProject(lenaSession, lenaXsrf, "UNKNOWNP");
        Project project = projectService.findByKey("UNKNOWNP").orElseThrow();

        mvc.perform(post("/api/projects/" + project.getId() + "/members")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "personaId": "does-not-exist",
                          "roles": ["DEV"]
                        }
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Unbekannte Persona: does-not-exist"));
    }

    @Test
    void addMemberByNameAndEmailReusesPersonaForSameEmail() throws Exception {
        Cookie lenaSession = login("pc-lena");
        Cookie lenaXsrf = xsrf();
        createProject(lenaSession, lenaXsrf, "MAILMEM");
        Project project = projectService.findByKey("MAILMEM").orElseThrow();
        String url = "/api/projects/" + project.getId() + "/members";

        mvc.perform(post(url)
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "name": "Mara Muster",
                          "email": "Mara.Muster@Example.org",
                          "roles": ["DEV"]
                        }
                        """))
                .andExpect(status().isOk());

        mvc.perform(get(url).cookie(lenaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == 'mara.muster@example.org')].personaName").value(hasItem("Mara Muster")))
                .andExpect(jsonPath("$[?(@.email == 'mara.muster@example.org')].roles[0]").value(hasItem("DEV")));

        // Same e-mail again (different case) -> same persona, roles are updated, no second membership
        mvc.perform(post(url)
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "name": "Mara Muster",
                          "email": "mara.muster@EXAMPLE.org",
                          "roles": ["PO"]
                        }
                        """))
                .andExpect(status().isOk());

        mvc.perform(get(url).cookie(lenaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)) // Lena (creator) + Mara
                .andExpect(jsonPath("$[?(@.email == 'mara.muster@example.org')].roles[0]").value(hasItem("PO")));
    }

    private void createProject(Cookie session, Cookie xsrf, String key) throws Exception {
        mvc.perform(post("/api/projects")
                .cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "key": "%s",
                          "name": "Project %s",
                          "defaultWorkflowTemplate": "standard-approval"
                        }
                        """.formatted(key, key)))
                .andExpect(status().isCreated());
    }

    @Test
    void projectLifecycleAndRbac() throws Exception {
        Cookie lenaSession = login("pc-lena");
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
        Cookie tomSession = login("pc-tom");
        mvc.perform(get("/api/projects/" + alpha.getId())
                .cookie(tomSession))
                .andExpect(status().isNotFound());

        // 4. Lena adds Tom as PO
        mvc.perform(post("/api/projects/" + alpha.getId() + "/members")
                .cookie(lenaSession, lenaXsrf).header("X-XSRF-TOKEN", lenaXsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "personaId": "pc-tom",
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
        mvc.perform(delete("/api/projects/" + alpha.getId() + "/members/pc-tom")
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
        var res = mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        return res.getCookie("XSRF-TOKEN");
    }
}
