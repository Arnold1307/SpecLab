package de.acme.speclab.audit.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.application.AuditLogService;
import de.acme.speclab.identity.AsPersona;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AuditControllerIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AuditLogService audit;
    @Autowired JdbcTemplate jdbc;
    @Autowired de.acme.speclab.identity.application.AccountService accounts;
    @Autowired de.acme.speclab.persona.Personas personas;
    @Autowired org.springframework.security.authentication.AuthenticationManager authenticationManager;
    @Autowired de.acme.speclab.identity.application.ApiTokenService tokens;
    @Autowired de.acme.speclab.feature.application.WorkItemService items;
    @Autowired de.acme.speclab.workshop.application.WorkshopService workshop;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void traceExportsRealWorkshopProvenanceAndExplicitMissingEvidence() throws Exception {
        jdbc.update("delete from work_item where key = 'PROJ-347'");
        jdbc.update("update local_ticket set linked = false where key = 'PROJ-347'");
        var persona = personas.find("lena").orElseThrow();
        items.createFromTicket("PROJ-347", persona);
        var session = workshop.start("PROJ-347", persona);
        var question = workshop.nextQuestion(session.id(), persona);
        mvc.perform(get("/api/compliance/trace/PROJ-347").with(AsPersona.as("lena")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.workItem.key").value("PROJ-347"))
                .andExpect(jsonPath("$.workshopTranscript[0].content").value(question.question().content()))
                .andExpect(jsonPath("$.gaps[?(@.code == 'GAP_NO_SPEC')]").isNotEmpty())
                .andExpect(jsonPath("$.auditHeadHash").isString());
        mvc.perform(get("/api/compliance/trace/PROJ-347/export").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(question.question().content())))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"compliance-trace.md\""));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void assignedAuditorCanLoginReadAndVerifyButCannotWriteOrUseOldTokens() throws Exception {
        String id = java.util.UUID.randomUUID().toString().replace("-", "");
        personas.provisionIfAbsent(id, "Auditor", de.acme.speclab.shared.Role.QA, "blue");
        var account = accounts.create(id, "test-password-123", id, false);
        var token = tokens.createToken("old-token", id, null, java.util.Set.of("workflow:read"), null);
        accounts.setAuditor(account.getId(), true);
        org.assertj.core.api.Assertions.assertThat(tokens.authenticate(token.rawToken())).isEmpty();
        var auth = authenticationManager.authenticate(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.unauthenticated(id, "test-password-123"));
        org.assertj.core.api.Assertions.assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_AUDITOR");
        mvc.perform(get("/api/audit").with(authentication(auth))).andExpect(status().isOk());
        mvc.perform(post("/api/audit/verify").with(authentication(auth)).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/features").with(authentication(auth)).with(csrf())
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void restrictsAllAuditAndTraceRoutes() throws Exception {
        mvc.perform(get("/api/audit")).andExpect(status().isUnauthorized());
        for (String route : new String[]{"/api/audit", "/api/audit/export/csv", "/api/compliance/trace/SPEC-1", "/api/compliance/trace/SPEC-1/export"}) {
            mvc.perform(get(route).with(AsPersona.as("tom", false))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/audit/verify").with(AsPersona.as("tom", false))).andExpect(status().isForbidden());
        mvc.perform(post("/api/audit/verify").with(user("auditor").roles("AUDITOR")).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true));
        mvc.perform(post("/api/features").with(user("auditor").roles("AUDITOR")).with(csrf())
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/audit/1").with(AsPersona.as("lena"))).andExpect(status().isNotFound());
    }

    @Test
    void filtersExportsAndDetectsTamperingAtExactSequence() throws Exception {
        var entry = audit.recordEvent("system", ActorKind.SYSTEM, null, "TEST_EXPORT", "SYSTEM", "test", Map.of());
        mvc.perform(get("/api/audit?action=TEST_EXPORT&from=2000-01-01T00:00:00Z").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].seq").value(entry.getSeq()))
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.totalPages").isNumber())
                .andExpect(jsonPath("$.pageable").doesNotExist())
                .andExpect(jsonPath("$.sort").doesNotExist());
        mvc.perform(get("/api/audit/export/csv?action=TEST_EXPORT").with(user("auditor").roles("AUDITOR")))
                .andExpect(status().isOk()).andExpect(header().string("Content-Disposition", "attachment; filename=\"audit-log.csv\""))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TEST_EXPORT")));
        mvc.perform(get("/api/audit?size=101").with(AsPersona.as("lena"))).andExpect(status().isBadRequest());
        jdbc.update("update audit_log set action = 'TAMPERED' where seq = ?", entry.getSeq());
        try {
            mvc.perform(post("/api/audit/verify").with(AsPersona.as("lena")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(false))
                    .andExpect(jsonPath("$.firstCorruptedSeq").value(entry.getSeq()));
        } finally { jdbc.update("update audit_log set action = 'TEST_EXPORT' where seq = ?", entry.getSeq()); }
    }
}
