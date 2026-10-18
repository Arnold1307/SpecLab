package de.acme.speclab.integration.api;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Wissensbasis: Dokumentliste aus dem Repository, Import in die Wissensbasis, Rechte und Pfadgrenzen. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class KnowledgeControllerTest {
    @Autowired MockMvc mvc;

    @Test
    void listsOnlyRootMarkdownAndDocsMarkdown() throws Exception {
        mvc.perform(get("/api/knowledge/documents").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].path").value(hasItem("README.md")))
                .andExpect(jsonPath("$[*].path").value(hasItem("docs/08-operations.md")))
                .andExpect(jsonPath("$[*].path").value(everyItem(matchesPattern("^(docs/.+\\.md|[^/]+\\.md)$"))));
    }

    @Test
    void returnsContentOfListedDocument() throws Exception {
        mvc.perform(get("/api/knowledge/documents/content").param("path", "README.md").with(AsPersona.as("tom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("SpecLab – Prototyp"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("docker compose up")));
    }

    @Test
    void importMakesDocumentCurrentInKnowledgeBase() throws Exception {
        mvc.perform(post("/api/knowledge/documents/import").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paths\":[\"README.md\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].path").value("README.md"))
                .andExpect(jsonPath("$[0].status").value("CURRENT"));
        mvc.perform(get("/api/knowledge/documents").with(AsPersona.as("tom")))
                .andExpect(jsonPath("$[?(@.path == 'README.md')].status").value(hasItem("CURRENT")));
    }

    @Test
    void nonAdminCannotImport() throws Exception {
        mvc.perform(post("/api/knowledge/documents/import").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paths\":[\"README.md\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesPathsOutsideTheRepositoryDocumentList() throws Exception {
        mvc.perform(post("/api/knowledge/documents/import").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paths\":[\"../backend/pom.xml\"]}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/knowledge/documents/content").param("path", "../backend/pom.xml").with(AsPersona.as("tom")))
                .andExpect(status().isNotFound());
    }

    @Test
    void emptySelectionIsRejected() throws Exception {
        mvc.perform(post("/api/knowledge/documents/import").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paths\":[]}"))
                .andExpect(status().isBadRequest());
    }
}
