package de.acme.speclab.spec.domain;

import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "scenario")
public class Scenario {
    @Id private UUID id = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "requirement_id") private Requirement requirement;
    private String title;
    @Column(name = "given_text") private String given;
    @Column(name = "when_text") private String when;
    @Column(name = "then_text") private String then;
    private String origin;
    @Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb")
    @Column(name = "decision_topics", columnDefinition = "jsonb") private List<String> decisionTopics = new ArrayList<>();
    @Column(name = "added_after_approval") private boolean addedAfterApproval;
    private int seq;
    @Column(name = "scenario_key") private UUID scenarioKey = UUID.randomUUID();
    @Column(name = "criterion_number") private Integer criterionNumber;
    @Version private long version;

    protected Scenario() {}
    Scenario(Requirement r, String title, String given, String when, String then, String origin, List<String> topics, int seq) {
        this.requirement = r; this.title = title; this.given = given; this.when = when; this.then = then;
        this.origin = origin; this.decisionTopics = topics == null ? new ArrayList<>() : new ArrayList<>(topics); this.seq = seq;
    }

    public void update(String title, String given, String when, String then) {
        this.title = title; this.given = given; this.when = when; this.then = then;
        if (!"MANUAL".equals(origin)) this.origin = "MANUAL";   // bearbeitete Szenarien überleben ein Erneuern
    }

    public UUID getId() { return id; }
    public UUID getScenarioKey() { return scenarioKey; }
    public Integer getCriterionNumber() { return criterionNumber; }
    public void assignCriterionNumber(int number) { this.criterionNumber = number; }
    public void keepKeyFrom(Scenario previous) {
        this.scenarioKey = previous.scenarioKey;
        this.criterionNumber = previous.criterionNumber;
    }
    public void keepKey(UUID key) { this.scenarioKey = key; }
    public Requirement getRequirement() { return requirement; }
    public String getTitle() { return title; }
    public String getGiven() { return given; }
    public String getWhen() { return when; }
    public String getThen() { return then; }
    public String getOrigin() { return origin; }
    public List<String> getDecisionTopics() { return decisionTopics; }
    public int getSeq() { return seq; }
}
