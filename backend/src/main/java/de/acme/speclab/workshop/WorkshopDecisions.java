package de.acme.speclab.workshop;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface WorkshopDecisions {
    List<DecisionView> decisionsFor(UUID workItemId);
    List<WorkshopExchange> transcript(UUID workItemId);
    int challengeAreasDone(UUID workItemId);
    Optional<WorkshopSummary> summary(UUID workItemId);
}
