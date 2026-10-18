package de.acme.speclab.feature;

import de.acme.speclab.TestcontainersConfig;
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

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// Jira status is written by exactly one listener: WorkflowTicketSyncListener, driven by the workflow template.
// A feature-stage change must not write to Jira on its own, or the same transition is sent twice.
@SpringBootTest
@Import(TestcontainersConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SingleJiraWriterTest {

    @Autowired ApplicationEventPublisher events;
    @MockitoBean TicketSystem tickets;

    @Test
    void featureStageChangeDoesNotWriteToJiraItself() {
        events.publishEvent(new StageChanged(UUID.randomUUID(), "PROJ-901", Stage.APPROVED, Stage.IN_DEMO, null));

        verify(tickets, never()).updateStatus(anyString(), anyString());
    }
}
