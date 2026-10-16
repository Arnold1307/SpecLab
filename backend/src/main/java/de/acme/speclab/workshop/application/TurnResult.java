package de.acme.speclab.workshop.application;
import de.acme.speclab.workshop.DecisionView;
import java.util.List;
public record TurnResult(MessageView question, List<DecisionView> decisions, List<String> areasDone, boolean readyForNextStep) {}
