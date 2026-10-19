package de.acme.speclab.knowledge.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.api.SpeclabPrincipal;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.infrastructure.KnowledgeSourceRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.shared.Role;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class KnowledgeApiTest {

    @Autowired MockMvc mvc;
    @Autowired ProjectService projects;
    @Autowired Personas personas;
    @Autowired KnowledgeSourceRepository sources;

    UUID projectId;
    UUID otherProjectId;

    @BeforeEach
    void setUp() {
        personas.provisionIfAbsent("kb-owner", "KB Owner", Role.PO, "#3b82f6");
        personas.provisionIfAbsent("kb-re", "KB RE", Role.RE, "#10b981");
        personas.provisionIfAbsent("kb-dev", "KB Dev", Role.DEV, "#f59e0b");
        personas.provisionIfAbsent("kb-outsider", "KB Außen", Role.DEV, "#ef4444");

        projectId = projects.createProject("KB" + randomKey(), "KB API", null, "standard-approval", "kb-owner").getId();
        projects.addOrUpdateMembership(projectId, "kb-re", Set.of(ProjectRole.RE), "MANUAL");
        projects.addOrUpdateMembership(projectId, "kb-dev", Set.of(ProjectRole.DEV), "MANUAL");

        otherProjectId = projects.createProject("KB" + randomKey(), "Anderes", null, "standard-approval", "kb-owner").getId();
    }

    /** Projektschlüssel müssen eindeutig sein; die Testdatenbank bleibt zwischen den Tests erhalten. */
    static String randomKey() {
        return UUID.randomUUID().toString().substring(0, 10).toUpperCase();
    }

    /** Nur Authentifizierung, ohne spring-security-test csrf(): dieses verändert die CSRF-Konfiguration für Nachbartests. */
    static RequestPostProcessor as(String personaId) {
        SpeclabPrincipal principal = new SpeclabPrincipal(UUID.nameUUIDFromBytes(personaId.getBytes()), personaId, personaId, false);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    /** Unsichere Requests wie der echte Client: XSRF-Cookie aus /api/auth/status plus Header. */
    RequestPostProcessor writeAs(String personaId) {
        return request -> {
            try {
                Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
                assertThat(xsrf).isNotNull();
                request.setCookies(xsrf);
                request.addHeader("X-XSRF-TOKEN", xsrf.getValue());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return as(personaId).postProcessRequest(request);
        };
    }

    @Test
    void developerReadsButCannotWrite() throws Exception {
        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(as("kb-dev")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/projects/{id}/knowledge", projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Glossar\",\"content\":\"Order = Bestellung\"}")
                        .with(writeAs("kb-dev")))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonMemberSeesNotFound() throws Exception {
        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(as("kb-outsider")))
                .andExpect(status().isNotFound());
    }

    @Test
    void requirementsEngineerUploadsMarkdownAndSeesIt() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "regeln.md", "text/markdown",
                "# Regeln".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/projects/{id}/knowledge/upload", projectId).file(file).with(writeAs("kb-re")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("regeln"))
                .andExpect(jsonPath("$.kind").value("FILE"));

        mvc.perform(get("/api/projects/{id}/knowledge", projectId).with(as("kb-dev")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("regeln"));
    }

    @Test
    void uploadOfUnsupportedFormatIsBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "bericht.pdf", "application/pdf", new byte[]{1, 2, 3});

        mvc.perform(multipart("/api/projects/{id}/knowledge/upload", projectId).file(file).with(writeAs("kb-re")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void curatorDeletesSourceAndDetailIsGone() throws Exception {
        MvcResult created = mvc.perform(post("/api/projects/{id}/knowledge", projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Glossar\",\"content\":\"Order = Bestellung\"}")
                        .with(writeAs("kb-re")))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mvc.perform(delete("/api/projects/{id}/knowledge/{sid}", projectId, id).with(writeAs("kb-re")))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/projects/{id}/knowledge/{sid}", projectId, id).with(as("kb-re")))
                .andExpect(status().isNotFound());
    }

    @Test
    void sourceOfAnotherProjectIsNotVisibleHere() throws Exception {
        MvcResult created = mvc.perform(post("/api/projects/{id}/knowledge", otherProjectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Fremd\",\"content\":\"geheim\"}")
                        .with(writeAs("kb-owner")))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/projects/{id}/knowledge/{sid}", projectId, id).with(as("kb-owner")))
                .andExpect(status().isNotFound());
    }

    @Test
    void releasedSpecsReturnedWithOriginForMembers() throws Exception {
        UUID workItemId = UUID.randomUUID();
        UUID specVersionId = UUID.randomUUID();
        UUID releaseId = UUID.randomUUID();

        KnowledgeSource specSource = new KnowledgeSource(projectId, "Spec: Warenkorb (v1)", KnowledgeKind.SPEC,
                null, "# Warenkorb Spec Inhalt", "system");
        specSource.attachOrigin(workItemId, specVersionId, releaseId, "!42", "c0ffee1234");
        sources.save(specSource);

        KnowledgeSource textSource = new KnowledgeSource(projectId, "Glossar", KnowledgeKind.TEXT,
                null, "Glossar Text", "kb-re");
        sources.save(textSource);

        mvc.perform(get("/api/projects/{id}/knowledge/specs", projectId).with(as("kb-dev")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Spec: Warenkorb (v1)"))
                .andExpect(jsonPath("$[0].workItemId").value(workItemId.toString()))
                .andExpect(jsonPath("$[0].specVersionId").value(specVersionId.toString()))
                .andExpect(jsonPath("$[0].releaseId").value(releaseId.toString()))
                .andExpect(jsonPath("$[0].mergeRequest").value("!42"))
                .andExpect(jsonPath("$[0].commitSha").value("c0ffee1234"));
    }

    @Test
    void releasedSpecsNonMemberSeesNotFound() throws Exception {
        mvc.perform(get("/api/projects/{id}/knowledge/specs", projectId).with(as("kb-outsider")))
                .andExpect(status().isNotFound());
    }
}
