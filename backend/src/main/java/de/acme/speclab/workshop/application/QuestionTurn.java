package de.acme.speclab.workshop.application;
import java.util.List;
public record QuestionTurn(DecisionDraft decision, String resolvesOpenPointId, List<String> newOpenPoints,
                           String challengeAreaDone, String question, List<String> choices,
                           List<String> sources, boolean readyForNextStep, String recommendedAnswer,
                           List<KbProposal> kbProposals) {
    public QuestionTurn(DecisionDraft decision, String resolvesOpenPointId, List<String> newOpenPoints,
                        String challengeAreaDone, String question, List<String> choices,
                        List<String> sources, boolean readyForNextStep, String recommendedAnswer) {
        this(decision, resolvesOpenPointId, newOpenPoints, challengeAreaDone, question, choices, sources,
                readyForNextStep, recommendedAnswer, List.of());
    }

    public record DecisionDraft(String topic, String text) {}
    public record KbProposal(String kind, String title, String text) {}
}
