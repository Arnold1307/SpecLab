package de.acme.speclab.workshop;
import java.util.UUID;
public record DecisionView(UUID id, String topic, String text, String status) {}
