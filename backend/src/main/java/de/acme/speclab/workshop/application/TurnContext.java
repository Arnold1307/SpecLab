package de.acme.speclab.workshop.application;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.domain.Step;
import java.util.List;
import java.util.UUID;
public record TurnContext(UUID workItemId, String ticketKey, String title, String description, Step step,
                          List<DecisionView> decisions, List<String> areasDone, int turnIndex,
                          String lastQuestion, String lastAnswer, String personaId, UUID projectId,
                          boolean withDocs) {
    public TurnContext(UUID workItemId, String ticketKey, String title, String description, Step step,
                       List<DecisionView> decisions, List<String> areasDone, int turnIndex,
                       String lastQuestion, String lastAnswer, String personaId, UUID projectId) {
        this(workItemId, ticketKey, title, description, step, decisions, areasDone, turnIndex,
                lastQuestion, lastAnswer, personaId, projectId, false);
    }
}
