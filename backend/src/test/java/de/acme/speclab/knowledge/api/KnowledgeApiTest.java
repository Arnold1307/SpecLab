package de.acme.speclab.knowledge.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.shared.Role;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class KnowledgeApiTest {

    @Autowired MockMvc mvc;
    @Autowired ProjectService projects;
    @Autowired Personas personas;

    UUID projectId;
    UUID otherProjectId;

    @BeforeEach
    void setUp() {
        personas.provisionIfAbsent("kb-owner", "KB Owner", Role.PO, "#3b82f6");
        personas.provisionIfAbsent("kb-re", "KB RE", Role.RE, "#10b981");
        personas.provisionIfAbsent("kb-dev", "KB Dev", Role.DEV, "#f59e0b");
        personas.provisionIfAbsent("kb-outsider", "KB Außen", Role.DEV, "#ef4444");

        Project p = projects.createProject("KBAPI" + System.nanoTime() % 100000, "KB API", null, "standard-approval", "kb-owner");
        projectId = p.getId();
        projects.addOrUpdateMembership(projectId, "kb-re", Set.of(ProjectRole.RE), "MANUAL");
        projects.addOrUpdateMembership(projectId, "kb-dev", Set.of(ProjectRole.DEV), "MANUAL");

        Project other = projects.createProject("KBOTH" + System.nanoTime() % 100000, "Anderes", null, "standard-approval", "kb-owner");
        otherProjectId = other.getId();
    }

    @Test
    void developerReadsButCannotWrite() throws Exception {
        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(AsPersona.as("kb-dev")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/projects/{id}/knowledge", projectId).with(AsPersona.as("kb-dev"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Glossar\",\"content\":\"Order = Bestellung\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonMemberSeesNotFound() throws Exception {
        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(AsPersona.as("kb-outsider")))
                .andExpect(status().isNotFound());
    }

    @Test
    void requirementsEngineerUploadsMarkdownAndSeesIt() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "regeln.md", "text/markdown",
                "# Regeln".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/projects/{id}/knowledge/upload", projectId).file(file).with(AsPersona.as("kb-re")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("regeln"))
                .andExpect(jsonPath("$.kind").value("FILE"));

        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(AsPersona.as("kb-dev")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("regeln"));
    }

    @Test
    void uploadOfUnsupportedFormatIsBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "bericht.pdf", "application/pdf", new byte[]{1, 2, 3});

        mvc.perform(multipart("/api/projects/{id}/knowledge/upload", projectId).file(file).with(AsPersona.as("kb-re")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void curatorDeletesSourceAndDetailIsGone() throws Exception {
        MvcResult created = mvc.perform(post("/api/projects/{id}/knowledge", projectId).with(AsPersona.as("kb-re"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Glossar\",\"content\":\"Order = Bestellung\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mvc.perform(delete("/api/projects/{id}/knowledge/{sid}", projectId, id).with(AsPersona.as("kb-re")))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/projects/{id}/knowledge/{sid}", projectId, id).with(AsPersona.as("kb-re")))
                .andExpect(status().isNotFound());
    }

    @Test
    void sourceOfAnotherProjectIsNotVisibleHere() throws Exception {
        MvcResult created = mvc.perform(post("/api/projects/{id}/knowledge", otherProjectId).with(AsPersona.as("kb-owner"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Fremd\",\"content\":\"geheim\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/projects/{id}/knowledge/{sid}", projectId, id).with(AsPersona.as("kb-owner")))
                .andExpect(status().isNotFound());
    }
}
