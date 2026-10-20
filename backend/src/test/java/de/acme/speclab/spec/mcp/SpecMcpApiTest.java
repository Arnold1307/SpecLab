package de.acme.speclab.spec.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.ApiTokenService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpecMcpApiTest {
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApiTokenService tokens;

    UUID vid;
    String token;
    String otherProjectToken;

    @BeforeEach
    void prepare() {
        vid = jdbc.sql("SELECT sv.id FROM spec_version sv JOIN work_item w ON sv.work_item_id = w.id"
                        + " WHERE w.key = 'PROJ-365' AND sv.version_no = 1").query(UUID.class).single();
        jdbc.sql("UPDATE spec_version SET status = 'APPROVED' WHERE id = :v").param("v", vid).update();
        token = tokens.createToken("MCP", "tom", DEFAULT_PROJECT, Set.of("spec:export"), null).rawToken();

        UUID other = UUID.fromString("00000000-0000-0000-0000-0000000000f2");
        jdbc.sql("INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at)"
                        + " VALUES (:id, 'OTHER', 'Anderes Projekt', null, 'standard-approval', false, now(), now())"
                        + " ON CONFLICT (id) DO NOTHING")
                .param("id", other).update();
        otherProjectToken = tokens.createToken("MCP-fremd", "tom", other, Set.of("spec:export"), null).rawToken();
    }

    @Test
    void withoutTokenIsRejected() throws Exception {
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\"}"))
           .andExpect(status().is4xxClientError());
    }

    @Test
    void tokenWithoutExportScopeIsRejected() throws Exception {
        String readOnly = tokens.createToken("Lesen", "tom", DEFAULT_PROJECT, Set.of("workflow:read"), null).rawToken();
        rpc(readOnly, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\"}")
           .andExpect(status().isForbidden());
    }

    @Test
    void initializeReturnsCapabilities() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.result.capabilities.resources").exists())
           .andExpect(jsonPath("$.result.capabilities.tools").exists())
           .andExpect(jsonPath("$.result.serverInfo.name").value("speclab"));
    }

    @Test
    void notificationReturnsAccepted() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}")
           .andExpect(status().isAccepted());
    }

    @Test
    void pingReturnsEmptyResult() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"ping\"}")
           .andExpect(jsonPath("$.result").exists())
           .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void getReturns405() throws Exception {
        mvc.perform(get("/mcp").header("Authorization", "Bearer " + token))
           .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void resourcesListContainsOwnApprovedVersion() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/list\"}")
           .andExpect(jsonPath("$.result.resources[?(@.uri == 'speclab://spec/" + vid + "')]").isNotEmpty())
           .andExpect(jsonPath("$.result.resources[0].mimeType").value("text/markdown"));
    }

    @Test
    void resourcesListOnlyContainsOwnProject() throws Exception {
        rpc(otherProjectToken, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"resources/list\"}")
           .andExpect(jsonPath("$.result.resources.length()").value(0));
    }

    @Test
    void resourcesReadEqualsExportEndpoint() throws Exception {
        String exported = mvc.perform(get("/api/export/specs/" + vid).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String read = JsonPath.read(rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"resources/read\","
                + "\"params\":{\"uri\":\"speclab://spec/" + vid + "\"}}").andReturn().getResponse().getContentAsString(),
                "$.result.contents[0].text");
        assertThat(read).isEqualTo(exported);
    }

    @Test
    void resourcesReadOfOtherProjectIsRefused() throws Exception {
        rpc(otherProjectToken, "{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"resources/read\","
                + "\"params\":{\"uri\":\"speclab://spec/" + vid + "\"}}")
           .andExpect(jsonPath("$.error.code").value(-32002));
    }

    @Test
    void toolsCallGetSpecMatchesExport() throws Exception {
        String exported = mvc.perform(get("/api/export/specs/" + vid).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        String text = JsonPath.read(rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"get_spec\",\"arguments\":{\"versionId\":\"" + vid + "\"}}}")
                .andReturn().getResponse().getContentAsString(), "$.result.content[0].text");
        assertThat(text).isEqualTo(exported);
    }

    @Test
    void searchSpecsFindsApprovedVersion() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"search_specs\",\"arguments\":{\"query\":\"Vertragsende\"}}}")
           .andExpect(jsonPath("$.result.content[0].text").value(org.hamcrest.Matchers.containsString(vid.toString())));
    }

    @Test
    void unknownMethodReturnsMinus32601() throws Exception {
        rpc(token, "{\"jsonrpc\":\"2.0\",\"id\":8,\"method\":\"does/notexist\"}")
           .andExpect(jsonPath("$.error.code").value(-32601));
    }

    private org.springframework.test.web.servlet.ResultActions rpc(String bearer, String body) throws Exception {
        return mvc.perform(post("/mcp").header("Authorization", "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
