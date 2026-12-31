package de.acme.speclab.search;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs in a transaction that is rolled back, so the seeded default project stays unchanged for other tests.
 * The default project (id 00000000-0000-0000-0000-000000000001) is the one the seed data uses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class SearchApiTest {

    static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    private void knowledge(UUID project, String title, String content, String status) {
        jdbc.sql("INSERT INTO knowledge_source (id, project_id, title, kind, file_name, content, size_chars, created_by, status) "
                + "VALUES (:id, :project, :title, 'GLOSSARY', NULL, :content, :size, 'lena', :status)")
                .param("id", UUID.randomUUID())
                .param("project", project)
                .param("title", title)
                .param("content", content)
                .param("size", content.length())
                .param("status", status)
                .update();
    }

    private void approveSpec(String why, String what) {
        jdbc.sql("UPDATE spec_version SET status = 'APPROVED', why = :why, what = :what "
                + "WHERE id = (SELECT sv.id FROM spec_version sv JOIN work_item w ON w.id = sv.work_item_id "
                + "WHERE w.project_id = :project ORDER BY sv.version_no LIMIT 1)")
                .param("why", why)
                .param("what", what)
                .param("project", DEFAULT_PROJECT)
                .update();
    }

    @Test
    void findsAcceptedKnowledgeForAnInflectedWordAndHighlightsIt() throws Exception {
        knowledge(DEFAULT_PROJECT, "Zahlungsabwicklung", "Zahlungen werden nach einem Fehler wiederholt.", "ACCEPTED");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "Zahlung").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].type").value("KNOWLEDGE"))
           .andExpect(jsonPath("$[0].title").value("Zahlungsabwicklung"))
           .andExpect(jsonPath("$[0].snippet").value(org.hamcrest.Matchers.containsString("[[Zahlungen]]")));
    }

    @Test
    void matchesUmlautsRegardlessOfCase() throws Exception {
        knowledge(DEFAULT_PROJECT, "Übergabe", "Die Übergabe an den Betrieb erfolgt schriftlich.", "ACCEPTED");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "ÜBERGABE").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].title").value("Übergabe"));
    }

    @Test
    void doesNotReturnProposalsOrRejectedKnowledge() throws Exception {
        knowledge(DEFAULT_PROJECT, "Entwurf", "Dieser Vorschlagstext ist noch nicht freigegeben.", "PROPOSED");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "Vorschlagstext").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void returnsApprovedSpecsWithTheirVersionAndNotDrafts() throws Exception {
        approveSpec("Der Zahlungsdienst braucht einen Retry.", "Ein Retry nach dem Fehler.");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "Retry").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].type").value("SPEC"))
           .andExpect(jsonPath("$[0].versionNo").isNumber())
           .andExpect(jsonPath("$[0].source").value(org.hamcrest.Matchers.startsWith("Spec ")));
    }

    @Test
    void filtersHitsByType() throws Exception {
        knowledge(DEFAULT_PROJECT, "Gemeinsames Stichwort", "Stichwort im Wissen.", "ACCEPTED");
        approveSpec("Stichwort in der Spec.", "Erklärung zum Stichwort.");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search")
                .param("q", "Stichwort")
                .param("type", "KNOWLEDGE")
                .with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[?(@.type == 'SPEC')]").doesNotExist())
           .andExpect(jsonPath("$[0].type").value("KNOWLEDGE"));

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search")
                .param("q", "Stichwort")
                .param("type", "SPEC")
                .with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[?(@.type == 'KNOWLEDGE')]").doesNotExist())
           .andExpect(jsonPath("$[0].type").value("SPEC"));
    }

    @Test
    void doesNotSearchOtherProjects() throws Exception {
        UUID other = UUID.randomUUID();
        jdbc.sql("INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at) "
                + "VALUES (:id, 'SEARCHOTHER', 'Anderes', '', 'standard-approval', false, now(), now())")
                .param("id", other).update();
        knowledge(other, "Fremd", "Dieses Geheimwort gehört nur dem anderen Projekt.", "ACCEPTED");

        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "Geheimwort").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void blankQueryReturnsNoHits() throws Exception {
        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "  ").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsAnonymousSearch() throws Exception {
        mvc.perform(get("/api/projects/" + DEFAULT_PROJECT + "/search").param("q", "Zahlung"))
           .andExpect(status().isUnauthorized());
    }
}
