package de.acme.speclab.spec.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.Role;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class LodestarIdeaImportIntegrationTest {
    private static final String PERSONA_ID = "lodestar-import-po";
    private static final UUID PROJECT_ID = WorkItemView.DEFAULT_PROJECT_ID;

    @Autowired MockMvc mvc;
    @Autowired ApiTokenService tokens;
    @Autowired Personas personas;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;

    @BeforeEach
    void grantProjectRole() {
        personas.provisionIfAbsent(PERSONA_ID, "Lodestar Import PO", Role.PO, "#336699");
        entityManager.flush();
        jdbc.update("""
                INSERT INTO project_membership (id, project_id, persona_id, roles, source, created_at)
                VALUES (?, ?, ?, 'PO,VIEWER', 'MANUAL', now())
                ON CONFLICT (project_id, persona_id) DO UPDATE SET roles = 'PO,VIEWER'
                """, UUID.randomUUID(), PROJECT_ID, PERSONA_ID);
    }

    @Test
    void acceptsThenDeduplicatesTheSameEventAndCreatesOneDraft() throws Exception {
        UUID eventId = UUID.randomUUID();
        String ideaRef = "IDEA-" + UUID.randomUUID();
        String token = token(PERSONA_ID, Set.of("idea:import"));

        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(eventId, ideaRef, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.event_id").value(eventId.toString()))
                .andExpect(jsonPath("$.receipt.status").value("accepted"))
                .andExpect(jsonPath("$.receipt.receiver").value("speclab"));

        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(eventId, ideaRef, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.status").value("duplicate"));

        assertThat(count("SELECT count(*) FROM lodestar_idea_inbox WHERE event_id = ?", eventId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM lodestar_idea_inbox WHERE idea_ref = ?", ideaRef)).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM work_item wi JOIN lodestar_idea_inbox inbox ON inbox.work_item_id = wi.id
                WHERE inbox.event_id = ?
                """, eventId)).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM spec_version sv JOIN lodestar_idea_inbox inbox ON inbox.spec_version_id = sv.id
                WHERE inbox.event_id = ?
                """, eventId)).isEqualTo(1);
    }

    @Test
    void rejectsInvalidPayloadAndReuseOfIdeaReferenceWithAnotherEvent() throws Exception {
        UUID invalidEventId = UUID.randomUUID();
        String invalidRef = "IDEA-" + UUID.randomUUID();
        String token = token(PERSONA_ID, Set.of("idea:import"));

        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(invalidEventId, invalidRef, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.status").value("rejected"));
        assertThat(count("SELECT count(*) FROM lodestar_idea_inbox WHERE event_id = ?", invalidEventId)).isZero();

        UUID acceptedEventId = UUID.randomUUID();
        String acceptedRef = "IDEA-" + UUID.randomUUID();
        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(acceptedEventId, acceptedRef, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.status").value("accepted"));

        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(UUID.randomUUID(), acceptedRef, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.status").value("rejected"))
                .andExpect(jsonPath("$.receipt.reason").isNotEmpty());
        assertThat(count("SELECT count(*) FROM lodestar_idea_inbox WHERE idea_ref = ?", acceptedRef)).isEqualTo(1);
    }

    @Test
    void requiresTheDedicatedImportScope() throws Exception {
        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token(PERSONA_ID, Set.of("project:read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(UUID.randomUUID(), "IDEA-" + UUID.randomUUID(), true)))
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresTheTokenCreatorToHaveTheProjectPoRole() throws Exception {
        String developerId = "lodestar-import-dev";
        personas.provisionIfAbsent(developerId, "Lodestar Import DEV", Role.DEV, "#336699");
        entityManager.flush();
        jdbc.update("""
                INSERT INTO project_membership (id, project_id, persona_id, roles, source, created_at)
                VALUES (?, ?, ?, 'DEV,VIEWER', 'MANUAL', now())
                """, UUID.randomUUID(), PROJECT_ID, developerId);
        String token = token(developerId, Set.of("idea:import"));

        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event(UUID.randomUUID(), "IDEA-" + UUID.randomUUID(), true)))
                .andExpect(status().isForbidden());
    }

    @Test
    void acknowledgesRejectedIdeasWithoutCreatingWorkItems() throws Exception {
        UUID eventId = UUID.randomUUID();
        String ideaRef = "IDEA-" + UUID.randomUUID();
        mvc.perform(post("/api/integrations/lodestar/events")
                        .header("Authorization", "Bearer " + token(PERSONA_ID, Set.of("idea:import")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "event_id":"%s",
                                  "event_type":"idea.rejected",
                                  "occurred_at":"%s",
                                  "trace_id":"%s",
                                  "source":{"system":"lodestar","instance":"test"},
                                  "payload":{
                                    "idea_ref":"%s",
                                    "decided_by":"product-owner",
                                    "decision_reason":"The expected impact does not justify prioritizing this idea."
                                  }
                                }
                                """.formatted(eventId, Instant.now(),
                                UUID.randomUUID().toString().replace("-", ""), ideaRef)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receipt.status").value("accepted"));
        assertThat(count("SELECT count(*) FROM lodestar_idea_inbox WHERE event_id = ?", eventId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM work_item WHERE key = ?", workItemKey(ideaRef))).isZero();
    }

    private String token(String personaId, Set<String> scopes) {
        return tokens.createToken("Lodestar import test", personaId, PROJECT_ID, scopes,
                Instant.now().plusSeconds(3600)).rawToken();
    }

    private int count(String sql, Object argument) {
        return jdbc.queryForObject(sql, Integer.class, argument);
    }

    private static String workItemKey(String ideaRef) {
        return "LD-" + ideaRef.substring(5).replace("-", "").substring(0, 29);
    }

    private static String event(UUID eventId, String ideaRef, boolean completeOutcome) {
        String outcome = completeOutcome
                ? "\"expected_outcome\":{\"metric\":\"Checkout errors\",\"baseline\":\"5%\",\"target\":\"2%\"}"
                : "\"expected_outcome\":{\"metric\":\"Checkout errors\",\"baseline\":\"5%\"}";
        return """
                {
                  "event_id":"%s",
                  "event_type":"idea.accepted",
                  "occurred_at":"%s",
                  "trace_id":"%s",
                  "source":{"system":"lodestar","instance":"test"},
                  "payload":{
                    "idea_ref":"%s",
                    "title":"Reduce checkout failures",
                    "problem":"Customers encounter intermittent errors during checkout.",
                    "target_group":"Online customers",
                    %s,
                    "decision_reason":"The expected impact justifies prioritizing this idea."
                  }
                }
                """.formatted(eventId, Instant.now(), UUID.randomUUID().toString().replace("-", ""),
                ideaRef, outcome);
    }
}
