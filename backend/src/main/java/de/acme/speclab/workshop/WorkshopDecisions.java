package de.acme.speclab.workshop;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface WorkshopDecisions {
    String workItemKeyForSession(java.util.UUID sessionId);
    List<DecisionView> decisionsFor(UUID workItemId);
    List<WorkshopExchange> transcript(UUID workItemId);
    int challengeAreasDone(UUID workItemId);
    Optional<WorkshopSummary> summary(UUID workItemId);
}
