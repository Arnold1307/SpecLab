package de.acme.speclab.workshop.application;
import de.acme.speclab.workshop.DecisionView;
import java.util.List;
import java.util.UUID;
public record SessionView(UUID id, String workItemKey, String step, int questionCount, List<String> areasDone,
                          List<MessageView> messages, List<DecisionView> decisions, UUID pendingQuestionId,
                          boolean readyForNextStep) {}
