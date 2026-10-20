package de.acme.speclab.workshop.application;
import java.util.List;
public record QuestionTurn(DecisionDraft decision, String resolvesOpenPointId, List<String> newOpenPoints,
                           String challengeAreaDone, String question, List<String> choices,
                           List<String> sources, boolean readyForNextStep, String recommendedAnswer) {
    public record DecisionDraft(String topic, String text) {}
}
