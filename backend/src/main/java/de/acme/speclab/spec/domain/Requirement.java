package de.acme.speclab.spec.domain;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "requirement")
public class Requirement {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "requirement_key", nullable = false) private UUID requirementKey = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "spec_version_id") private SpecVersion specVersion;
    private String capability;
    private String title;
    private String text;
    private int seq;

    @OneToMany(mappedBy = "requirement", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq ASC")
    private List<Scenario> scenarios = new ArrayList<>();

    protected Requirement() {}
    Requirement(SpecVersion v, String capability, String title, String text, int seq) {
        this.specVersion = v; this.capability = capability; this.title = title; this.text = text; this.seq = seq;
    }

    public Scenario addScenario(String title, String given, String when, String then, String origin, List<String> topics) {
        Scenario s = new Scenario(this, title, given, when, then, origin, topics, scenarios.size() + 1);
        scenarios.add(s);
        return s;
    }

    public UUID getId() { return id; }
    public String getCapability() { return capability; }
    public String getTitle() { return title; }
    public String getText() { return text; }
    public int getSeq() { return seq; }
    public List<Scenario> getScenarios() { return scenarios; }
}
