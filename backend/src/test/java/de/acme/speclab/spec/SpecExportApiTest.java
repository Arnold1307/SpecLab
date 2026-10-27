package de.acme.speclab.spec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.application.FactorySpecValidator;
import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Problem;
import de.acme.speclab.spec.application.FactorySpecValidator.Unavailable;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import de.acme.speclab.spec.application.SpecExportService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpecExportApiTest {
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApiTokenService tokens;
    @Autowired SpecExportService export;

    /** Der Validator ist in dieser Klasse ein Mock; die Tests legen das Ergebnis fest. */
    @MockitoBean FactorySpecValidator validator;

    UUID vid;
    String rawToken;
    UUID tokenId;

    /** Seed-Version PROJ-365 v1 (IN_REVIEW) wird freigegeben; Tom (DEV) hat ein Token mit spec:export. */
    @BeforeEach
    void prepare() {
        vid = jdbc.sql("SELECT sv.id FROM spec_version sv JOIN work_item w ON sv.work_item_id = w.id"
                        + " WHERE w.key = 'PROJ-365' AND sv.version_no = 1").query(UUID.class).single();
        jdbc.sql("UPDATE spec_version SET status = 'APPROVED' WHERE id = :v").param("v", vid).update();
        var created = tokens.createToken("Export-Test", "tom", DEFAULT_PROJECT, Set.of("spec:export"), null);
        rawToken = created.rawToken();
        tokenId = created.token().getId();
        when(validator.validate(anyString())).thenReturn(new Valid());
    }

    @Test
    void factorySpecIsDeliveredWithHashAndAudited() throws Exception {
        long before = auditCount("SPEC_EXPORTED_FACTORY");
        mvc.perform(get("/api/export/specs/" + vid + "/factory-spec").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.parseMediaType("text/markdown")))
                .andExpect(header().string("X-Factory-Spec-Hash", org.hamcrest.Matchers.startsWith("sha256:")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("format: factory-spec/v1")));
        assertThat(auditCount("SPEC_EXPORTED_FACTORY")).isEqualTo(before + 1);
    }

    @Test
    void invalidFactorySpecIsRejectedWithErrorsAndNoPackage() throws Exception {
        when(validator.validate(anyString()))
                .thenReturn(new Invalid(List.of(new Problem("/acceptanceCriteria/0/given", "fehlt"))));
        mvc.perform(get("/api/export/specs/" + vid + "/factory-spec").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/acceptanceCriteria/0/given")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("format: factory-spec/v1"))));
    }

    @Test
    void factorySpecFailsClosedWithoutValidator() throws Exception {
        when(validator.validate(anyString())).thenReturn(new Unavailable("nicht eingerichtet"));
        mvc.perform(get("/api/export/specs/" + vid + "/factory-spec").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("format: factory-spec/v1"))));
    }

    @Test
    void sessionUserGetsFactorySpecWithHash() throws Exception {
        mvc.perform(get("/api/specs/" + vid + "/factory-spec").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Factory-Spec-Hash", org.hamcrest.Matchers.startsWith("sha256:")));
    }

    @Test
    void apiTokenIsNotAllowedOnSessionFactorySpecEndpoint() throws Exception {
        mvc.perform(get("/api/specs/" + vid + "/factory-spec").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void factorySpecWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/export/specs/" + vid + "/factory-spec"))
                .andExpect(status().is4xxClientError());
    }

    private long auditCount(String action) {
        return jdbc.sql("SELECT count(*) FROM audit_log WHERE action = :a AND target_id = :t")
                .param("a", action).param("t", vid.toString()).query(Long.class).single();
    }

    @Test
    void exportMatchesRenderer() throws Exception {
        String body = mvc.perform(get("/api/export/specs/" + vid).header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String rendered = export.render(vid, new ApiClientContext(tokenId, DEFAULT_PROJECT, "tom"));
        assertThat(body).isEqualTo(rendered);
        assertThat(body).contains("Versions-ID: " + vid).contains("Status: APPROVED");
    }

    @Test
    void exportIsDownloadedAsAttachment() throws Exception {
        mvc.perform(get("/api/export/specs/" + vid).header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=")));
    }

    @Test
    void exportWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/export/specs/" + vid))
                .andExpect(status().is4xxClientError())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Versions-ID"))));
    }

    @Test
    void exportWithScopeWorkflowReadOnlyIsForbidden() throws Exception {
        String readOnly = tokens.createToken("Lesen", "tom", DEFAULT_PROJECT, Set.of("workflow:read"), null).rawToken();
        mvc.perform(get("/api/export/specs/" + vid).header("Authorization", "Bearer " + readOnly))
                .andExpect(status().isForbidden());
    }
}
