package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.AiUnavailableException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class SpecGenerationKnowledgeTest {

    static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID ITEM = UUID.randomUUID();

    /** Liefert keine verwertbare Spec, damit die Generierung nach dem Prompt-Aufbau abbricht. */
    final List<LlmRequest> sent = new ArrayList<>();
    final LlmGateway llm = new LlmGateway() {
        @Override public String complete(LlmRequest request) { return ""; }
        @Override public <T> T structured(LlmRequest request, Class<T> type) { sent.add(request); return null; }
        @Override public AiStatus status() { return new AiStatus("anthropic", "test", false, "test"); }
    };

    final List<UUID> askedProjects = new ArrayList<>();

    SpecGenerationService service(String knowledgeBlock) {
        WorkItems workItems = mock(WorkItems.class);
        when(workItems.get("PROJ-1")).thenReturn(new WorkItemView(ITEM, PROJECT, "PROJ-1", "FEATURE", "cat", "hoch",
                "Zahlungen", "Wiederholung von Zahlungen", null, Stage.DRAFT, null, null, null, null,
                Instant.now(), Instant.now()));
        WorkshopDecisions decisions = mock(WorkshopDecisions.class);
        when(decisions.decisionsFor(ITEM)).thenReturn(List.of(
                new DecisionView(UUID.randomUUID(), "Anbieter", "Stripe", "DECIDED")));
        KnowledgeContext knowledge = (projectId, maxChars) -> {
            askedProjects.add(projectId);
            return knowledgeBlock;
        };
        return new SpecGenerationService(workItems, decisions, llm, mock(SpecService.class),
                mock(TransactionTemplate.class), knowledge, null);
    }

    String generateAndCaptureUserPrompt(String knowledgeBlock) {
        PersonaView who = new PersonaView("lena", "Lena", Role.RE, "#3b82f6");
        assertThatThrownBy(() -> service(knowledgeBlock).generate("PROJ-1", who, s -> { }))
                .isInstanceOf(AiUnavailableException.class);
        return sent.get(0).user();
    }

    @Test
    void knowledgeBlockComesBeforeTheTicketInThePrompt() {
        String user = generateAndCaptureUserPrompt("<wissensbasis>\nGLOSSAR\n</wissensbasis>\n");

        assertThat(user).contains("GLOSSAR");
        assertThat(user.indexOf("GLOSSAR")).isLessThan(user.indexOf("<ticket source=\"ticket:PROJ-1\">"));
        assertThat(askedProjects).containsExactly(PROJECT);
    }

    @Test
    void promptWithoutKnowledgeStartsWithTheTicket() {
        String user = generateAndCaptureUserPrompt("");

        assertThat(user).startsWith("<ticket source=\"ticket:PROJ-1\">");
    }
}
