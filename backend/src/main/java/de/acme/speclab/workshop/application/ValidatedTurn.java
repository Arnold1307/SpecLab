package de.acme.speclab.workshop.application;
import de.acme.speclab.workshop.domain.ChallengeArea;
import java.util.List;
import java.util.UUID;
public record ValidatedTurn(QuestionTurn.DecisionDraft decision, UUID resolvesOpenPointId, List<String> newOpenPoints,
                            ChallengeArea challengeAreaDone, String question, List<String> choices,
                            List<String> sources, boolean readyForNextStep, String recommendedAnswer,
                            List<QuestionTurn.KbProposal> kbProposals) {}
