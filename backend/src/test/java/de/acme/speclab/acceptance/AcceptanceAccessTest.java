package de.acme.speclab.acceptance;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.acceptance.infrastructure.AcceptanceRepository;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gate 2 über HTTP: wer darf in welcher Rolle abnehmen? Personas: lena=RE, tom=DEV, sara=QA, paul=PO. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class AcceptanceAccessTest {
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired WorkItemRepository workItems;
    @Autowired SpecVersionRepository specs;
    @Autowired StageService stages;
    @Autowired AcceptanceRepository acceptances;
    @Autowired ApiTokenService tokens;
    @Autowired JdbcTemplate jdbc;

    private UUID itemId;
    private UUID specId;

    @BeforeEach
    void specInAcceptance() {
        var item = workItems.saveAndFlush(
                WorkItem.fromTicket("PROJ-960", "Abnahme", "Test", "FEATURE", "HIGH", "test", "lena"));
        itemId = item.getId();
        stages.systemMove(itemId, Stage.IN_ACCEPTANCE, "lena", "test");
        specId = specs.saveAndFlush(new SpecVersion(itemId, 1)).getId();
    }

    @Test
    void qaAndReCompleteGate2InTheirOwnRoles() throws Exception {
        accept("sara", "QA").andExpect(status().isOk());
        assertThat(stages.currentStage(itemId)).isEqualTo(Stage.IN_ACCEPTANCE);
        accept("lena", "RE").andExpect(status().isOk());
        assertThat(stages.currentStage(itemId)).isEqualTo(Stage.ACCEPTED);
    }

    @Test
    void personsWithoutQaOrReRoleCannotCompleteGate2() throws Exception {
        accept("tom", "QA").andExpect(status().isForbidden());
        accept("paul", "RE").andExpect(status().isForbidden());
        assertNothingAccepted();
    }

    @Test
    void qaCannotAcceptAsRe() throws Exception {
        accept("sara", "RE").andExpect(status().isForbidden());
        assertNothingAccepted();
    }

    @Test
    void orgAdminNeedsTheRoleToo() throws Exception {
        // lena ist in den Tests Org-Admin mit der Projektrolle RE.
        accept("lena", "QA").andExpect(status().isForbidden());
        assertNothingAccepted();
    }

    @Test
    void onlyQaAndReAreAcceptanceRoles() throws Exception {
        accept("tom", "DEV").andExpect(status().isConflict());
        mvc.perform(post(url("/accept")).with(AsPersona.as("sara"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertNothingAccepted();
    }

    @Test
    void personOutsideTheProjectNeitherSeesNorAccepts() throws Exception {
        jdbc.update("DELETE FROM project_membership WHERE persona_id = 'sara' AND project_id = ?", DEFAULT_PROJECT);
        accept("sara", "QA").andExpect(status().isNotFound());
        mvc.perform(get(url("")).with(AsPersona.as("sara"))).andExpect(status().isNotFound());
        assertNothingAccepted();
    }

    @Test
    void retestNeedsTheAssignedRole() throws Exception {
        accept("sara", "QA").andExpect(status().isOk());
        retest("sara", "RE").andExpect(status().isForbidden());
        assertThat(stages.currentStage(itemId)).isEqualTo(Stage.IN_ACCEPTANCE);
        retest("sara", "QA").andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("RETEST_NEEDED"));
        assertThat(stages.currentStage(itemId)).isEqualTo(Stage.DEMO_DONE);
    }

    @Test
    void apiTokenCannotAccept() throws Exception {
        String token = tokens.createToken("Gate 2", "sara", DEFAULT_PROJECT, Set.of("spec:read", "spec:write"), null).rawToken();
        mvc.perform(post(url("/accept")).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"QA\"}"))
                .andExpect(status().isForbidden());
        assertNothingAccepted();
    }

    private ResultActions accept(String who, String role) throws Exception {
        return mvc.perform(post(url("/accept")).with(AsPersona.as(who)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + role + "\",\"comment\":\"Ok\"}"));
    }

    private ResultActions retest(String who, String role) throws Exception {
        return mvc.perform(post(url("/request-retest")).with(AsPersona.as(who)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + role + "\",\"reason\":\"Fehler gefunden\"}"));
    }

    private String url(String suffix) { return "/api/specs/" + specId + "/acceptance" + suffix; }

    private void assertNothingAccepted() {
        assertThat(acceptances.findBySpecVersionId(specId)).isEmpty();
        assertThat(stages.currentStage(itemId)).isEqualTo(Stage.IN_ACCEPTANCE);
    }
}
