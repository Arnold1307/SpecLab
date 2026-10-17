package de.acme.speclab.ai;

public record AiStatus(String provider, String model, boolean scripted, String description) {}
