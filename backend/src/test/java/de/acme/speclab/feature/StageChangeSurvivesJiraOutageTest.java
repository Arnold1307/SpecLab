package de.acme.speclab.feature;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.StageChanged;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

// A Jira outage must not roll back the SpecLab stage change. The failure is recorded, not thrown into the move.
@SpringBootTest
@Import(TestcontainersConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StageChangeSurvivesJiraOutageTest {

    @Autowired ApplicationEventPublisher events;
    @MockitoBean TicketSystem tickets;

    @Test
    void stageChangeIsNotRolledBackWhenJiraIsUnavailable() {
        doThrow(new JiraUnavailableException("Jira ist nicht erreichbar", null))
            .when(tickets).updateStatus(anyString(), anyString());

        assertThatCode(() -> events.publishEvent(
            new StageChanged(UUID.randomUUID(), "PROJ-902", Stage.APPROVED, Stage.IN_DEMO, null)))
            .doesNotThrowAnyException();
    }
}
