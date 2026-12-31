package de.acme.speclab.overview;

import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class OverviewApiTest {
    @Autowired MockMvc mvc;

    @Test
    void boardHasSixColumnsWithSeedCounts() throws Exception {
        mvc.perform(get("/api/board").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.columns.length()").value(6))
           .andExpect(jsonPath("$.columns[0].label").value("Entwurf"))
           .andExpect(jsonPath("$.columns[0].jiraStatus").value("To Do"))
           .andExpect(jsonPath("$.columns[4].cards.length()").value(6))
           .andExpect(jsonPath("$.counts.incidents").value(8));
        mvc.perform(get("/api/board?filter=INCIDENTS").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.columns[1].cards[0].key").value("PROJ-370"));
    }

    @Test
    void myDayForLenaAndTomListsPendingApproval() throws Exception {
        mvc.perform(get("/api/my-day?projectId=00000000-0000-0000-0000-000000000001").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.tasks[?(@.key=='PROJ-365')].kind").value("APPROVE"))
           .andExpect(jsonPath("$.tasks[?(@.key=='PROJ-365')].link").value("/items/PROJ-365/freigabe"))
           .andExpect(jsonPath("$.tasks[?(@.key=='PROJ-362')].kind").value("CONTINUE_WORKSHOP"));
        mvc.perform(get("/api/my-day?projectId=00000000-0000-0000-0000-000000000001").with(AsPersona.as("tom")))
           .andExpect(jsonPath("$.tasks[?(@.key=='PROJ-365')].kind").value("APPROVE"))
           .andExpect(jsonPath("$.tasks[?(@.key=='PROJ-368')].kind").value("IMPLEMENT"));
        mvc.perform(get("/api/my-day?projectId=00000000-0000-0000-0000-000000000001").with(AsPersona.as("paul")))
           .andExpect(jsonPath("$.tasks[0].kind").value("WATCH"))
           .andExpect(jsonPath("$.stats.inAcceptance").value(6));
    }

    @Test
    void timelineShowsCreationAndStageChange() throws Exception {
        mvc.perform(get("/api/work-items/PROJ-365/timeline").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$[0].text").value("Angelegt"))
           .andExpect(jsonPath("$[1].text").value("Freigabe · Stand aus JIRA übernommen"));
    }
}
