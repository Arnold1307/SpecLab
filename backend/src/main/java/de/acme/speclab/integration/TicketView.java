package de.acme.speclab.integration;

public record TicketView(String key, String title, String type, String priority, String status,
                         String description, boolean linked, String moduleHint) {}
