package de.acme.speclab.overview.api;

import de.acme.speclab.persona.PersonaView;
import java.time.Instant;
import java.util.List;

public final class Dtos {
    private Dtos() {}
    public record CardView(String key, String title, String type, String category, String priority, String stageHint, List<PersonaView> responsible) {}
    public record ColumnView(String stage, String label, String jiraStatus, List<CardView> cards) {}
    public record Counts(int all, int features, int incidents) {}
    public record BoardView(List<ColumnView> columns, Counts counts, Instant lastSync) {}
    public record MyTask(String kind, String key, String title, String text, String link) {}
    public record Stats(int inWork, int awaitingApproval, int inAcceptance, int liveThisWeek) {}
    public record MyDayView(PersonaView persona, List<MyTask> tasks, Stats stats, List<CardView> recent) {}
    public record TimelineEntry(Instant at, String kind, String text, String personaName) {}
}
